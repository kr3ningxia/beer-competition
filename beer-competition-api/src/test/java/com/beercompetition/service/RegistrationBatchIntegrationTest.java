package com.beercompetition.service;

import com.beercompetition.registration.entry.PortalEntryService;
import com.beercompetition.competition.command.CompetitionCommandService;
import com.beercompetition.pojo.dto.CompetitionBaseInfoUpdateRequest;
import com.beercompetition.pojo.vo.RegistrationBatchQuoteVO;
import com.beercompetition.pojo.vo.RegistrationBatchVO;
import com.beercompetition.registration.entry.AdminEntryService;
import com.beercompetition.registration.payment.EntryPaymentAdminService;
import com.beercompetition.registration.refund.EntryRefundService;
import com.beercompetition.pojo.dto.AdminBankTransferProcessRequest;
import com.beercompetition.pojo.dto.AdminEntryStatusRequest;
import com.beercompetition.pojo.dto.NotificationRuleUpdateRequest;
import com.beercompetition.pojo.dto.PortalEntryBatchQuoteRequest;
import com.beercompetition.pojo.dto.PortalEntryBatchSubmitRequest;
import com.beercompetition.pojo.dto.PortalEntryRefundRequest;
import com.beercompetition.pojo.dto.PortalEntrySubmitRequest;
import com.beercompetition.pojo.dto.PortalBankTransferSubmitRequest;
import com.beercompetition.pojo.dto.PortalPaymentOrderBankTransferRequest;
import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.enums.RegistrationBatchStatus;
import com.beercompetition.properties.EmailNotificationProperties;
import com.beercompetition.testsupport.BeerCompetitionTestData;
import com.beercompetition.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegistrationBatchIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BeerCompetitionTestData testData;

    @Autowired
    private RegistrationBatchService registrationBatchService;

    @Autowired
    private CompetitionCommandService competitionCommandService;

    @Autowired
    private BatchPaymentService batchPaymentService;

    @Autowired
    private BankTransferPaymentService bankTransferPaymentService;

    @Autowired
    private PortalEntryService portalEntryService;

    @Autowired
    private AdminEntryService adminEntryService;

    @Autowired
    private EntryPaymentAdminService entryPaymentAdminService;

    @Autowired
    private EntryRefundService entryRefundService;

    @Autowired
    private WechatPaymentService wechatPaymentService;

    @Autowired
    private EmailNotificationService emailNotificationService;

    @Autowired
    private EmailNotificationProperties emailNotificationProperties;

    @AfterEach
    void resetEmailNotificationProperties() {
        emailNotificationProperties.setRegistrationNotificationEnabled(false);
    }

    @Test
    void batchSubmitEnqueuesOrganizerRegistrationEmailOnce() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        Long competitionId = fixture.competition().getId();
        asAdmin(1L);
        emailNotificationService.getConfiguration(competitionId);
        NotificationRuleUpdateRequest rule = new NotificationRuleUpdateRequest();
        rule.setEventCode("REGISTRATION_SUBMITTED");
        rule.setEnabled(true);
        rule.setScheduleMode("IMMEDIATE");
        rule.setRecipientEmails("ops-test@example.com");
        emailNotificationService.updateRule(competitionId, rule);
        emailNotificationProperties.setRegistrationNotificationEnabled(true);

        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(competitionId,
                batchRequest(fixture, "EMAIL-1", "邮件酒款甲", "邮件酒款乙"));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM email_delivery WHERE competition_id = ? AND event_code = 'REGISTRATION_SUBMITTED'",
                Integer.class, competitionId);
        assertThat(count).isEqualTo(1);
        String dedupKey = jdbcTemplate.queryForObject(
                "SELECT dedup_key FROM email_delivery WHERE competition_id = ? AND event_code = 'REGISTRATION_SUBMITTED'",
                String.class, competitionId);
        assertThat(dedupKey).isEqualTo("BATCH:" + batch.getId());
        assertThat(emailNotificationService.enqueueRegistrationSubmitted(batch.getId())).isZero();

        jdbcTemplate.update("DELETE FROM email_delivery WHERE competition_id = ?", competitionId);
        jdbcTemplate.update("DELETE FROM competition_notification_rule WHERE competition_id = ?", competitionId);
    }

    @Test
    void batchSubmitIsIdempotentAndSupportsPaymentAndSingleEntryRefund() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());

        PortalEntryBatchQuoteRequest quoteRequest = new PortalEntryBatchQuoteRequest();
        quoteRequest.setEntryCount(2);
        var quote = registrationBatchService.quote(fixture.competition().getId(), quoteRequest);
        assertThat(quote.getTotalAmount()).isEqualByComparingTo("200.00");

        PortalEntryBatchSubmitRequest request = batchRequest(fixture, "IDEMPOTENT-1", "酒款甲", "酒款乙");
        var batch = registrationBatchService.submit(fixture.competition().getId(), request);
        var repeated = registrationBatchService.submit(fixture.competition().getId(), request);

        assertThat(repeated.getId()).isEqualTo(batch.getId());
        assertThat(batch.getEntries()).hasSize(2);
        assertThat(batch.getTotalAmount()).isEqualByComparingTo("200.00");
        assertThat(batch.getEntries()).allMatch(entry -> batch.getId().equals(entry.getRegistrationBatchId()));
        assertThat(batch.getEntries()).allMatch(entry -> batch.getPaymentOrderId().equals(entry.getPaymentOrderId()));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ?", Integer.class, batch.getId()))
                .isEqualTo(2);

        batchPaymentService.simulatePayment(batch.getPaymentOrderId());
        var paid = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(paid.getPaymentStatus()).isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(paid.getEntries()).allMatch(entry -> EntryStatus.REGISTERED.name().equals(entry.getStatus()));

        PortalEntryRefundRequest refundRequest = new PortalEntryRefundRequest();
        refundRequest.setReason("批次单款退款测试");
        entryRefundService.requestPortalEntryRefund(paid.getEntries().get(0).getId(), refundRequest);

        var partiallyRefunded = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(partiallyRefunded.getStatus()).isEqualTo(RegistrationBatchStatus.PARTIALLY_REFUNDED.name());
        assertThat(partiallyRefunded.getPaymentStatus()).isEqualTo(PaymentOrderStatus.PARTIALLY_REFUNDED.name());
        assertThat(partiallyRefunded.getRefundedAmount()).isEqualByComparingTo("100.00");
        assertThat(partiallyRefunded.getEntries().get(0).getPaymentStatus())
                .isEqualTo(EntryPaymentStatus.REFUNDED.name());
        assertThat(partiallyRefunded.getEntries().get(1).getPaymentStatus())
                .isEqualTo(EntryPaymentStatus.PAID.name());
    }

    @Test
    void batchBankTransferConfirmsAllEntriesTogether() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "BANK-1", "转账酒款甲", "转账酒款乙"));

        PortalPaymentOrderBankTransferRequest transferRequest = new PortalPaymentOrderBankTransferRequest();
        transferRequest.setPayerName("批次付款账户");
        assertThatThrownBy(() -> bankTransferPaymentService.submitPortalOrderTransfer(
                batch.getPaymentOrderId(), transferRequest))
                .hasMessageContaining("请上传付款凭证");

        transferRequest.setVoucherAssetId(insertVoucherAsset(fixture.portalA().account().getId()));
        var transfer = bankTransferPaymentService.submitPortalOrderTransfer(batch.getPaymentOrderId(), transferRequest);
        assertThat(transfer.getEntryCount()).isEqualTo(2);
        assertThat(transfer.getEntries())
                .extracting(entry -> entry.getEntryName())
                .containsExactly(testRun + "-转账酒款甲", testRun + "-转账酒款乙");
        assertThat(transfer.getEntries())
                .extracting(entry -> entry.getAmount())
                .allMatch(amount -> amount.compareTo(new BigDecimal("100.00")) == 0);
        assertThat(batchPaymentService.getPortalPaymentStatus(batch.getPaymentOrderId()).getStatus())
                .isEqualTo(PaymentOrderStatus.PENDING_CONFIRM.name());

        asAdmin(1L);
        bankTransferPaymentService.confirmTransfer(transfer.getId(), new AdminBankTransferProcessRequest());

        asPortal(fixture.portalA().account().getId());
        var paid = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(paid.getPaymentStatus()).isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(paid.getEntries()).allMatch(entry -> EntryPaymentStatus.PAID.name().equals(entry.getPaymentStatus()));
    }

    @Test
    void batchWechatJsapiUsesAggregateOrderAndCompletesAllEntries() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "JSAPI-1", "JSAPI酒款甲", "JSAPI酒款乙"));

        var jsapi = batchPaymentService.createJsapiPayment(batch.getPaymentOrderId(), "mock-code");

        assertThat(jsapi.getMode()).isEqualTo("MOCK");
        assertThat(jsapi.getOutTradeNo()).isNotBlank();
        assertThat(jsapi.getPayParams()).isNotNull();
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());
        assertThat(registrationBatchService.getPortalBatch(batch.getId()).getEntries())
                .allMatch(entry -> EntryPaymentStatus.PAID.name().equals(entry.getPaymentStatus()));
    }

    @Test
    void aggregateOrderEntriesRejectLegacySinglePaymentAndCancelActions() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "LEGACY-GUARD-1", "统一付款酒款甲", "统一付款酒款乙"));
        Long entryId = batch.getEntries().get(0).getId();

        assertThatThrownBy(() -> wechatPaymentService.createNativePayment(entryId))
                .hasMessageContaining("统一付款订单");
        assertThatThrownBy(() -> entryPaymentAdminService.simulatePayment(entryId))
                .hasMessageContaining("按整批完成付款");

        PortalBankTransferSubmitRequest transferRequest = new PortalBankTransferSubmitRequest();
        transferRequest.setEntryId(entryId);
        transferRequest.setVoucherAssetId(insertVoucherAsset(fixture.portalA().account().getId()));
        assertThatThrownBy(() -> bankTransferPaymentService.submitPortalTransfer(transferRequest))
                .hasMessageContaining("按整批提交银行转账");

        asAdmin(1L);
        AdminEntryStatusRequest confirmation = new AdminEntryStatusRequest();
        confirmation.setReason("现场核对整批到账");
        entryPaymentAdminService.confirmPayment(entryId, confirmation);
        asPortal(fixture.portalA().account().getId());
        assertThat(registrationBatchService.getPortalBatch(batch.getId()).getPaymentStatus())
                .isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(registrationBatchService.getPortalBatch(batch.getId()).getEntries())
                .allMatch(item -> EntryPaymentStatus.PAID.name().equals(item.getPaymentStatus()));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT pay_method FROM payment_order WHERE id = ?", String.class, batch.getPaymentOrderId()))
                .isEqualTo("MANUAL");
    }

    @Test
    void manualConfirmationRequiresReasonAndRejectsCanceledOrderItem() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "MANUAL-GUARD-1", "现场确认酒款", "已取消酒款"));
        Long entryId = batch.getEntries().get(0).getId();
        asAdmin(1L);
        assertThatThrownBy(() -> entryPaymentAdminService.confirmPayment(entryId))
                .hasMessageContaining("到账依据");
        jdbcTemplate.update("UPDATE beer_entry SET status = 'CANCELED' WHERE id = ?", batch.getEntries().get(1).getId());
        AdminEntryStatusRequest confirmation = new AdminEntryStatusRequest();
        confirmation.setReason("现场核对到账");
        assertThatThrownBy(() -> entryPaymentAdminService.confirmPayment(entryId, confirmation))
                .hasMessageContaining("不处于待支付状态");
    }

    @Test
    void adminCancellationOnlyCancelsCurrentEntryInUnpaidBatch() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "CANCEL-BATCH-1", "取消酒款甲", "取消酒款乙"));
        asAdmin(1L);
        AdminEntryStatusRequest cancellation = new AdminEntryStatusRequest();
        cancellation.setReason("厂商确认撤回这一款");
        adminEntryService.cancelEntry(batch.getEntries().get(0).getId(), cancellation);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM payment_order WHERE id = ?", String.class, batch.getPaymentOrderId()))
                .isEqualTo(PaymentOrderStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT amount FROM payment_order WHERE id = ?", BigDecimal.class, batch.getPaymentOrderId()))
                .isEqualByComparingTo("100.00");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'CANCELED'",
                Integer.class, batch.getId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'PENDING_PAYMENT'",
                Integer.class, batch.getId())).isEqualTo(1);
        asPortal(fixture.portalA().account().getId());
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'REGISTERED'",
                Integer.class, batch.getId())).isEqualTo(1);
    }

    @Test
    void adminCanCancelWholeUnpaidBatchExplicitly() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "CANCEL-ORDER-1", "整单取消甲", "整单取消乙"));
        asAdmin(1L);
        AdminEntryStatusRequest cancellation = new AdminEntryStatusRequest();
        cancellation.setReason("厂商确认整批撤回");
        int canceledCount = adminEntryService.cancelOrder(batch.getEntries().get(0).getId(), cancellation);

        assertThat(canceledCount).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM payment_order WHERE id = ?", String.class, batch.getPaymentOrderId()))
                .isEqualTo(PaymentOrderStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'CANCELED'",
                Integer.class, batch.getId())).isEqualTo(2);
    }

    @Test
    void overdueAggregateOrderExpiresAndReopensInPlaceForRepayment() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "EXPIRY-1", "过期重付酒款"));
        Long orderId = batch.getPaymentOrderId();
        Long entryId = batch.getEntries().get(0).getId();

        batchPaymentService.createNativePayment(orderId);
        jdbcTemplate.update("UPDATE payment_order SET expire_time = DATE_SUB(NOW(), INTERVAL 5 MINUTE) WHERE id = ?",
                orderId);

        var expiredStatus = batchPaymentService.getPortalPaymentStatus(orderId);
        assertThat(expiredStatus.getStatus()).isEqualTo(PaymentOrderStatus.EXPIRED.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM entry_payment WHERE beer_entry_id = ?", String.class, entryId))
                .isEqualTo(EntryPaymentStatus.EXPIRED.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM payment_order_item WHERE payment_order_id = ?", String.class, orderId))
                .isEqualTo(EntryPaymentStatus.EXPIRED.name());
        // 过期不回退酒款状态，厂商仍可原地重付
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM beer_entry WHERE id = ?", String.class, entryId))
                .isEqualTo(EntryStatus.PENDING_PAYMENT.name());

        var reopened = batchPaymentService.createNativePayment(orderId);
        assertThat(reopened.getPaymentStatus()).isEqualTo(PaymentOrderStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM entry_payment WHERE beer_entry_id = ?", String.class, entryId))
                .isEqualTo(EntryPaymentStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT registration_batch_id FROM payment_order WHERE id = ?", Long.class, orderId))
                .isEqualTo(batch.getId());

        // 重新支付后仍可正常到账并完成报名
        batchPaymentService.simulatePayment(orderId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM beer_entry WHERE id = ?", String.class, entryId))
                .isEqualTo(EntryStatus.REGISTERED.name());
    }

    @Test
    void staleAggregateOrderIsReconciledFromLegacyPaidEntryData() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "LEGACY-RECONCILE-1", "历史兼容酒款"));
        Long entryId = batch.getEntries().get(0).getId();

        jdbcTemplate.update("UPDATE entry_payment SET status = 'PAID', pay_method = 'MOCK', "
                        + "paid_amount = amount, paid_time = NOW() WHERE beer_entry_id = ?", entryId);
        jdbcTemplate.update("UPDATE beer_entry SET status = 'REGISTERED' WHERE id = ?", entryId);

        var reconciled = batchPaymentService.getPortalPaymentStatus(batch.getPaymentOrderId());
        assertThat(reconciled.getStatus()).isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM payment_order_item WHERE payment_order_id = ?", String.class,
                batch.getPaymentOrderId())).isEqualTo(EntryPaymentStatus.PAID.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM registration_batch WHERE id = ?", String.class,
                batch.getId())).isEqualTo(RegistrationBatchStatus.PAID.name());
    }

    @Test
    void firstEntryAndRepeatableGiftsUseEarlyBirdPricesAndOnlyOneBatch() {
        var fixture = promotionFixture();
        Long competitionId = fixture.competition().getId();
        jdbcTemplate.update("UPDATE competition SET early_bird_fee = 80, early_bird_deadline = ? WHERE id = ?",
                LocalDateTime.now().plusHours(1), competitionId);
        asPortal(fixture.portalA().account().getId());
        var quote = quote(competitionId, 7);
        assertThat(quote.getTotalAmount()).isEqualByComparingTo("320.00");
        assertThat(quote.getEarlyBirdDiscountAmount()).isEqualByComparingTo("140.00");
        assertThat(quote.getFirstEntryDiscountAmount()).isEqualByComparingTo("80.00");
        assertThat(quote.getGiftDiscountAmount()).isEqualByComparingTo("160.00");
        assertThat(quote.getPriceItems()).extracting(item -> item.getPromotionType())
                .containsExactly("FIRST_ENTRY", "NONE", "NONE", "BATCH_GIFT", "NONE", "NONE", "BATCH_GIFT");

        var request = batchRequest(fixture, "PROMOS", "甲", "乙", "丙", "丁", "戊", "己", "庚");
        request.setExpectedTotalAmount(quote.getTotalAmount());
        request.setPricingVersion(quote.getPricingVersion());
        var batch = registrationBatchService.submit(competitionId, request);
        assertThat(quote(competitionId, 2).getFirstEntryReservedOrderId()).isEqualTo(batch.getPaymentOrderId());
        assertThatThrownBy(() -> registrationBatchService.submit(competitionId, batchRequest(fixture, "OTHER", "辛")))
                .hasMessageContaining("请先处理该订单");
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());
        assertThat(quote(competitionId, 2).getTotalAmount()).isEqualByComparingTo("160.00");
        assertThat(quote(competitionId, 3).getTotalAmount()).isEqualByComparingTo("160.00");
    }

    @Test
    void confirmedFreeEntryKeepsItsConsumedEligibilityAfterZeroRefund() {
        var fixture = promotionFixture();
        Long competitionId = fixture.competition().getId();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(competitionId, batchRequest(fixture, "FREE", "首款"));
        assertThat(batch.getPaymentStatus()).isEqualTo(PaymentOrderStatus.PAID.name());
        Long entryId = batch.getEntries().get(0).getId();
        assertThat(entryRefundService.previewPortalEntryRefund(entryId).getRefundAmount()).isEqualByComparingTo("0");
        PortalEntryRefundRequest refundRequest = new PortalEntryRefundRequest();
        refundRequest.setReason("取消参赛");
        entryRefundService.requestPortalEntryRefund(entryId, refundRequest);
        assertThat(portalEntryService.getPortalEntry(entryId).getStatus()).isEqualTo(EntryStatus.CANCELED.name());
        assertThat(quote(competitionId, 1).getTotalAmount()).isEqualByComparingTo("100");
        asPortal(fixture.portalB().account().getId());
        assertThat(quote(competitionId, 1).getTotalAmount()).isEqualByComparingTo("0");
    }

    @Test
    void cancelPendingEntriesRecalculatesGiftsAndCanConfirmRemainingFreeEntry() {
        var fixture = promotionFixture();
        Long competitionId = fixture.competition().getId();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(competitionId, batchRequest(fixture, "CANCEL", "一", "二", "三", "四"));
        portalEntryService.cancelPortalEntry(batch.getEntries().get(1).getId());
        var updated = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(updated.getTotalAmount()).isEqualByComparingTo("200");
        assertThat(portalEntryService.getPortalEntry(batch.getEntries().get(3).getId()).getPayment().getAmount())
                .isEqualByComparingTo("100");

        portalEntryService.cancelPortalEntry(batch.getEntries().get(2).getId());
        portalEntryService.cancelPortalEntry(batch.getEntries().get(3).getId());
        updated = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(updated.getPaymentStatus()).isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(updated.getTotalAmount()).isEqualByComparingTo("0");
        assertThat(portalEntryService.getPortalEntry(batch.getEntries().get(0).getId()).getStatus())
                .isEqualTo(EntryStatus.REGISTERED.name());
    }

    @Test
    void refundingPaidGroupMemberCancelsConfirmedGiftAndKeepsUnrelatedEntries() {
        var fixture = promotionFixture();
        Long competitionId = fixture.competition().getId();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(competitionId, batchRequest(fixture, "REFUND", "首款", "收费一", "收费二", "赠送"));
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());

        Long paidId = batch.getEntries().get(1).getId();
        Long giftId = batch.getEntries().get(3).getId();
        var preview = entryRefundService.previewPortalEntryRefund(paidId);
        assertThat(preview.getRelatedGifts()).extracting(gift -> gift.id()).containsExactly(giftId);
        assertThat(preview.getRefundAmount()).isEqualByComparingTo("100");
        PortalEntryRefundRequest request = new PortalEntryRefundRequest();
        request.setReason("取消参赛");
        assertThatThrownBy(() -> entryRefundService.requestPortalEntryRefund(paidId, request))
                .hasMessageContaining("重新确认");
        request.setRelatedGiftEntryIds(List.of(giftId));
        request.setExpectedRefundAmount(preview.getRefundAmount());
        entryRefundService.requestPortalEntryRefund(paidId, request);

        var refunded = registrationBatchService.getPortalBatch(batch.getId());
        assertThat(refunded.getRefundedAmount()).isEqualByComparingTo("100");
        assertThat(refunded.getEntries()).extracting(entry -> entry.getStatus())
                .containsExactly("REGISTERED", "CANCELED", "REGISTERED", "CANCELED");
    }

    @Test
    void simultaneousFirstEntriesCanOnlyUseOneFreeRegistration() throws Exception {
        var fixture = promotionFixture();
        Long competitionId = fixture.competition().getId();
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var left = executor.submit(submitAfterSignal(fixture, "CONCURRENT-A", start));
            var right = executor.submit(submitAfterSignal(fixture, "CONCURRENT-B", start));
            start.countDown();
            assertThat(List.of(left.get(10, TimeUnit.SECONDS).getTotalAmount(),
                            right.get(10, TimeUnit.SECONDS).getTotalAmount()))
                    .usingElementComparator(BigDecimal::compareTo)
                    .containsExactlyInAnyOrder(BigDecimal.ZERO, new BigDecimal("100"));
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM entry_payment p JOIN beer_entry e ON e.id = p.beer_entry_id
                    WHERE e.competition_id = ? AND p.promotion_type = 'FIRST_ENTRY'
                    """, Integer.class, competitionId)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private Callable<RegistrationBatchVO> submitAfterSignal(BeerCompetitionTestData.Fixture fixture, String key,
                                                            CountDownLatch start) {
        return () -> {
            asPortal(fixture.portalA().account().getId());
            try {
                start.await();
                return registrationBatchService.submit(fixture.competition().getId(), batchRequest(fixture, key, key));
            } finally {
                clearUser();
            }
        };
    }

    @Test
    void promotionConfigurationIsSavedAndLockedWithOtherFees() {
        var fixture = openFixture();
        var competition = fixture.competition();
        Long id = competition.getId();
        jdbcTemplate.update("UPDATE competition SET status = 'DRAFT' WHERE id = ?", id);
        asAdmin(1L);

        var request = new CompetitionBaseInfoUpdateRequest();
        request.setName(competition.getName());
        request.setCode(competition.getCode());
        request.setCompetitionDate(competition.getCompetitionDate());
        request.setRegistrationStart(competition.getRegistrationStart());
        request.setRegistrationDeadline(competition.getRegistrationDeadline());
        request.setDescription("赛事简介");
        request.setEntryFee(competition.getEntryFee());
        request.setFirstEntryFree(true);
        request.setBuyQuantity(2);
        request.setGiftQuantity(1);
        request.setTierPricingEnabled(true);
        assertThatThrownBy(() -> competitionCommandService.updateBaseInfo(id, request))
                .hasMessageContaining("只能选择一种");
        request.setTierPricingEnabled(false);
        var saved = competitionCommandService.updateBaseInfo(id, request);
        assertThat(saved.getFirstEntryFree()).isTrue();
        assertThat(saved.getBuyQuantity()).isEqualTo(2);
        assertThat(saved.getGiftQuantity()).isEqualTo(1);

        jdbcTemplate.update("UPDATE competition SET status = 'REGISTRATION_OPEN' WHERE id = ?", id);
        request.setName(saved.getName());
        request.setCode(saved.getCode());
        request.setRegistrationStart(saved.getRegistrationStart());
        request.setFirstEntryFree(false);
        assertThatThrownBy(() -> competitionCommandService.updateBaseInfo(id, request))
                .hasMessageContaining("报名费用规则已锁定");
    }

    private BeerCompetitionTestData.Fixture promotionFixture() {
        var fixture = openFixture();
        jdbcTemplate.update("UPDATE competition SET first_entry_free = 1, buy_quantity = 2, gift_quantity = 1 WHERE id = ?",
                fixture.competition().getId());
        return fixture;
    }

    private RegistrationBatchQuoteVO quote(Long competitionId, int count) {
        var request = new PortalEntryBatchQuoteRequest();
        request.setEntryCount(count);
        return registrationBatchService.quote(competitionId, request);
    }

    private BeerCompetitionTestData.Fixture openFixture() {
        BeerCompetitionTestData.Fixture fixture = testData.createFixture(testRun);
        jdbcTemplate.update("UPDATE competition SET status = ? WHERE id = ?",
                CompetitionStatus.REGISTRATION_OPEN.name(), fixture.competition().getId());
        return fixture;
    }

    private PortalEntryBatchSubmitRequest batchRequest(BeerCompetitionTestData.Fixture fixture,
                                                       String idempotencyKey, String... names) {
        PortalEntryBatchSubmitRequest request = new PortalEntryBatchSubmitRequest();
        request.setIdempotencyKey(testRun + "-" + idempotencyKey);
        request.setRulesAccepted(true);
        request.setEntries(List.of(names).stream()
                .map(name -> entryRequest(fixture, name))
                .toList());
        return request;
    }

    private PortalEntrySubmitRequest entryRequest(BeerCompetitionTestData.Fixture fixture, String name) {
        PortalEntrySubmitRequest request = new PortalEntrySubmitRequest();
        request.setName(testRun + "-" + name);
        request.setCategoryId(fixture.category().getId());
        request.setStyle(testRun + "-风格");
        request.setAbv(new BigDecimal("5.50"));
        return request;
    }

    private Long insertVoucherAsset(Long portalAccountId) {
        String filename = testRun + "-batch-voucher.pdf";
        jdbcTemplate.update("""
                INSERT INTO file_asset
                  (business_type, owner_type, owner_id, storage_provider, file_name, storage_path, public_url, create_time)
                VALUES ('BANK_TRANSFER_VOUCHER', 'PORTAL_ACCOUNT', ?, 'local', ?, ?, ?, NOW())
                """, portalAccountId, filename, "uploads/BANK_TRANSFER_VOUCHER/" + filename,
                "/uploads/BANK_TRANSFER_VOUCHER/" + filename);
        return jdbcTemplate.queryForObject("SELECT id FROM file_asset WHERE file_name = ? ORDER BY id DESC LIMIT 1",
                Long.class, filename);
    }
}
