package com.beercompetition.service;

import com.beercompetition.common.exception.BaseException;
import com.beercompetition.pojo.dto.AdminBankTransferProcessRequest;
import com.beercompetition.pojo.dto.AdminEntryBatchDeleteRequest;
import com.beercompetition.pojo.dto.AdminEntryDeleteRequest;
import com.beercompetition.pojo.dto.AdminEntryStatusRequest;
import com.beercompetition.pojo.dto.PortalEntryBatchSubmitRequest;
import com.beercompetition.pojo.dto.PortalEntrySubmitRequest;
import com.beercompetition.pojo.dto.PortalPaymentOrderBankTransferRequest;
import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.vo.AdminEntryDeleteImpactVO;
import com.beercompetition.pojo.vo.AdminEntryVO;
import com.beercompetition.registration.entry.AdminEntryService;
import com.beercompetition.testsupport.BeerCompetitionTestData;
import com.beercompetition.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 覆盖“拆单删除”“整单取消”和旧数据兼容。
 */
class AdminEntryDeletionIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BeerCompetitionTestData testData;

    @Autowired
    private RegistrationBatchService registrationBatchService;

    @Autowired
    private BatchPaymentService batchPaymentService;

    @Autowired
    private BankTransferPaymentService bankTransferPaymentService;

    @Autowired
    private AdminEntryService adminEntryService;

    @Test
    void deleteOneOfFiveKeepsOthersPendingAndRecalculatesOrder() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "DELETE-ONE", "待删甲", "保留乙", "保留丙", "保留丁", "保留戊"));
        Long deletedEntryId = batch.getEntries().get(0).getId();
        var firstPay = batchPaymentService.createNativePayment(batch.getPaymentOrderId());
        String oldOutTradeNo = firstPay.getOutTradeNo();
        assertThat(firstPay.getAmount()).isEqualByComparingTo("500.00");

        asAdmin(1L);
        AdminEntryDeleteImpactVO impact = adminEntryService.getAdminEntryDeleteImpact(deletedEntryId);
        assertThat(impact.getOrderAdjustRequired()).isTrue();
        assertThat(impact.getOrderMemberCount()).isEqualTo(5);
        assertThat(impact.getPaymentOrderAmount()).isEqualByComparingTo("500.00");
        assertThat(impact.getBlockerCode()).isNull();

        assertThatThrownBy(() -> adminEntryService.administrativelyDeleteEntry(deletedEntryId,
                deleteRequest(impact.getShortCode() + "X")))
                .hasMessageContaining("短编号不匹配");

        var result = adminEntryService.administrativelyDeleteEntry(deletedEntryId,
                deleteRequest(impact.getShortCode()));
        assertThat(result.getDeletedCount()).isEqualTo(1);
        assertThat(result.getRemainingPayableAmount()).isEqualByComparingTo("400.00");
        assertThat(result.getOrderCanceled()).isFalse();

        assertThat(jdbcTemplate.queryForObject("SELECT deleted_flag FROM beer_entry WHERE id = ?",
                Integer.class, deletedEntryId)).isEqualTo(1);
        for (int i = 1; i < 5; i++) {
            Long entryId = batch.getEntries().get(i).getId();
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM beer_entry WHERE id = ?",
                    String.class, entryId)).isEqualTo(EntryStatus.PENDING_PAYMENT.name());
            assertThat(jdbcTemplate.queryForObject("SELECT deleted_flag FROM beer_entry WHERE id = ?",
                    Integer.class, entryId)).isZero();
        }
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("400.00");
        assertThat(jdbcTemplate.queryForObject("SELECT code_url FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT out_trade_no FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT wechat_trade_state FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo("CLOSED");
        assertThat(jdbcTemplate.queryForObject("SELECT entry_count FROM registration_batch WHERE id = ?",
                Integer.class, batch.getId())).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT total_amount FROM registration_batch WHERE id = ?",
                BigDecimal.class, batch.getId())).isEqualByComparingTo("400.00");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_payment WHERE beer_entry_id = ?",
                String.class, deletedEntryId)).isEqualTo(EntryPaymentStatus.CANCELED.name());

        // 旧支付码失效，重新发起支付按新金额生成新单
        asPortal(fixture.portalA().account().getId());
        var secondPay = batchPaymentService.createNativePayment(batch.getPaymentOrderId());
        assertThat(secondPay.getAmount()).isEqualByComparingTo("400.00");
        assertThat(secondPay.getOutTradeNo()).isNotEqualTo(oldOutTradeNo);
        assertThat(secondPay.getCodeUrl()).isNotBlank();

        batchPaymentService.simulatePayment(batch.getPaymentOrderId());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.PAID.name());
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("400.00");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'REGISTERED'",
                Integer.class, batch.getId())).isEqualTo(4);
        // 被拆出的酒款付款记录保持已取消，不会被整单支付覆盖
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_payment WHERE beer_entry_id = ?",
                String.class, deletedEntryId)).isEqualTo(EntryPaymentStatus.CANCELED.name());
    }

    @Test
    void deleteLastPendingEntryCancelsOrderAndBatch() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "DELETE-LAST", "最后一款甲", "最后一款乙"));
        Long firstId = batch.getEntries().get(0).getId();
        Long secondId = batch.getEntries().get(1).getId();

        asAdmin(1L);
        AdminEntryDeleteImpactVO firstImpact = adminEntryService.getAdminEntryDeleteImpact(firstId);
        adminEntryService.administrativelyDeleteEntry(firstId, deleteRequest(firstImpact.getShortCode()));
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("100.00");

        AdminEntryDeleteImpactVO secondImpact = adminEntryService.getAdminEntryDeleteImpact(secondId);
        var result = adminEntryService.administrativelyDeleteEntry(secondId,
                deleteRequest(secondImpact.getShortCode()));
        assertThat(result.getOrderCanceled()).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM registration_batch WHERE id = ?",
                String.class, batch.getId())).isEqualTo("CANCELED");
        assertThat(jdbcTemplate.queryForObject("SELECT entry_count FROM registration_batch WHERE id = ?",
                Integer.class, batch.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND deleted_flag = 0",
                Integer.class, batch.getId())).isZero();
    }

    @Test
    void pendingBankTransferBlocksDeleteUntilTransferIsRejected() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "TRANSFER-PENDING", "转账待确认甲", "转账待确认乙"));

        PortalPaymentOrderBankTransferRequest transferRequest = new PortalPaymentOrderBankTransferRequest();
        transferRequest.setPayerName("批次付款账户");
        transferRequest.setVoucherAssetId(insertVoucherAsset(fixture.portalA().account().getId()));
        var transfer = bankTransferPaymentService.submitPortalOrderTransfer(batch.getPaymentOrderId(), transferRequest);
        Long entryId = batch.getEntries().get(0).getId();

        asAdmin(1L);
        AdminEntryDeleteImpactVO blocked = adminEntryService.getAdminEntryDeleteImpact(entryId);
        assertThat(blocked.getBlockerCode()).isEqualTo("BANK_TRANSFER_PENDING");
        assertThatThrownBy(() -> adminEntryService.administrativelyDeleteEntry(entryId,
                deleteRequest(blocked.getShortCode())))
                .hasMessageContaining("等待转账确认");

        AdminBankTransferProcessRequest rejectRequest = new AdminBankTransferProcessRequest();
        rejectRequest.setAdminNote("金额不符，驳回后重新付款");
        bankTransferPaymentService.rejectTransfer(transfer.getId(), rejectRequest);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.UNPAID.name());

        AdminEntryDeleteImpactVO reopened = adminEntryService.getAdminEntryDeleteImpact(entryId);
        assertThat(reopened.getBlockerCode()).isNull();
        assertThat(reopened.getOrderAdjustRequired()).isTrue();
        var result = adminEntryService.administrativelyDeleteEntry(entryId,
                deleteRequest(reopened.getShortCode()));
        assertThat(result.getDeletedCount()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("100.00");
    }

    @Test
    void refundedEntryUsesLatestLabelAndKeepsFinancialRecord() {
        BeerCompetitionTestData.Fixture fixture = testData.createFixture(testRun);
        var entry = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-已退款酒款", EntryStatus.CANCELED, false);
        jdbcTemplate.update("UPDATE entry_payment SET status = 'REFUNDED', paid_amount = amount, "
                + "paid_time = NOW() WHERE beer_entry_id = ?", entry.getId());
        jdbcTemplate.update("UPDATE entry_scan_label SET status = 'DISABLED' WHERE beer_entry_id = ?", entry.getId());

        asAdmin(1L);
        AdminEntryDeleteImpactVO impact = adminEntryService.getAdminEntryDeleteImpact(entry.getId());
        assertThat(impact.getShortCode()).isEqualTo("S" + entry.getId());
        assertThat(impact.getBlockerCode()).isNull();

        adminEntryService.administrativelyDeleteEntry(entry.getId(), deleteRequest(impact.getShortCode()));
        assertThat(jdbcTemplate.queryForObject("SELECT deleted_flag FROM beer_entry WHERE id = ?",
                Integer.class, entry.getId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_payment WHERE beer_entry_id = ?",
                String.class, entry.getId())).isEqualTo(EntryPaymentStatus.REFUNDED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM entry_payment WHERE beer_entry_id = ?",
                BigDecimal.class, entry.getId())).isEqualByComparingTo("100.00");
    }

    @Test
    void activeRefundBlocksDelete() {
        BeerCompetitionTestData.Fixture fixture = testData.createFixture(testRun);
        var entry = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-退款中酒款", EntryStatus.CANCELED, false);
        jdbcTemplate.update("""
                INSERT INTO entry_refund (beer_entry_id, entry_payment_id, refund_no, amount, status, reason, requested_time)
                SELECT ?, id, CONCAT('IT-REFUND-', UUID()), amount, 'REQUESTED', '测试未结退款', NOW()
                FROM entry_payment WHERE beer_entry_id = ?
                """, entry.getId(), entry.getId());

        asAdmin(1L);
        AdminEntryDeleteImpactVO impact = adminEntryService.getAdminEntryDeleteImpact(entry.getId());
        assertThat(impact.getBlockerCode()).isEqualTo("REFUND_IN_PROGRESS");
        assertThatThrownBy(() -> adminEntryService.administrativelyDeleteEntry(entry.getId(),
                deleteRequest(impact.getShortCode())))
                .hasMessageContaining("未结退款");
    }

    @Test
    void batchDeleteOnlyAcceptsCanceledEntries() {
        BeerCompetitionTestData.Fixture fixture = testData.createFixture(testRun);
        var canceledOne = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-批量取消甲", EntryStatus.CANCELED, false);
        var canceledTwo = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-批量取消乙", EntryStatus.CANCELED, false);
        var registered = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-正常酒款", EntryStatus.REGISTERED, true);

        asAdmin(1L);
        AdminEntryBatchDeleteRequest batchRequest = new AdminEntryBatchDeleteRequest();
        batchRequest.setEntryIds(List.of(canceledOne.getId(), canceledTwo.getId()));
        batchRequest.setReason("清理历史已取消酒款");
        var result = adminEntryService.administrativelyDeleteEntries(batchRequest);
        assertThat(result.getDeletedCount()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM beer_entry WHERE id IN (?, ?) "
                        + "AND deleted_flag = 1", Integer.class, canceledOne.getId(), canceledTwo.getId()))
                .isEqualTo(2);

        AdminEntryBatchDeleteRequest invalidRequest = new AdminEntryBatchDeleteRequest();
        invalidRequest.setEntryIds(List.of(registered.getId()));
        invalidRequest.setReason("误删正常酒款");
        assertThatThrownBy(() -> adminEntryService.administrativelyDeleteEntries(invalidRequest))
                .hasMessageContaining("不是已取消酒款");
        assertThat(jdbcTemplate.queryForObject("SELECT deleted_flag FROM beer_entry WHERE id = ?",
                Integer.class, registered.getId())).isZero();
    }

    @Test
    void cancelSingleEntryFromOrderOnlyAffectsThatEntry() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "CANCEL-ONE", "取消甲", "保留乙", "保留丙"));
        Long canceledId = batch.getEntries().get(0).getId();

        asAdmin(1L);
        AdminEntryStatusRequest request = new AdminEntryStatusRequest();
        request.setReason("只取消这一款");
        adminEntryService.cancelEntry(canceledId, request);

        assertThat(jdbcTemplate.queryForObject("SELECT status FROM beer_entry WHERE id = ?",
                String.class, canceledId)).isEqualTo(EntryStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'PENDING_PAYMENT'",
                Integer.class, batch.getId())).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("200.00");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_scan_label WHERE beer_entry_id = ?",
                String.class, canceledId)).isEqualTo("DISABLED");
    }

    @Test
    void wholeOrderCancelCancelsAllMembers() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "CANCEL-ALL", "整单取消甲", "整单取消乙", "整单取消丙"));

        asAdmin(1L);
        AdminEntryStatusRequest request = new AdminEntryStatusRequest();
        request.setReason("厂商确认整批退出");
        int canceledCount = adminEntryService.cancelOrder(batch.getEntries().get(0).getId(), request);

        assertThat(canceledCount).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'CANCELED'",
                Integer.class, batch.getId())).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM entry_scan_label l JOIN beer_entry e ON e.id = l.beer_entry_id "
                        + "WHERE e.registration_batch_id = ? AND l.status = 'DISABLED'",
                Integer.class, batch.getId())).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM registration_batch WHERE id = ?",
                String.class, batch.getId())).isEqualTo("CANCELED");
    }

    @Test
    void legacyExpiredOrderEntryCanStillBeDeleted() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "LEGACY-EXPIRED", "历史结果酒款", "历史保留酒款"));
        Long legacyEntryId = batch.getEntries().get(0).getId();

        // 模拟历史数据：订单已过期，成员酒款已经进入结果流程
        jdbcTemplate.update("UPDATE payment_order SET status = 'EXPIRED' WHERE id = ?", batch.getPaymentOrderId());
        jdbcTemplate.update("UPDATE payment_order_item SET status = 'EXPIRED' WHERE payment_order_id = ?",
                batch.getPaymentOrderId());
        jdbcTemplate.update("UPDATE entry_payment SET status = 'EXPIRED' WHERE beer_entry_id IN (?, ?)",
                batch.getEntries().get(0).getId(), batch.getEntries().get(1).getId());
        jdbcTemplate.update("UPDATE beer_entry SET status = 'RESULT_PUBLISHED' WHERE id = ?", legacyEntryId);

        asAdmin(1L);
        AdminEntryDeleteImpactVO impact = adminEntryService.getAdminEntryDeleteImpact(legacyEntryId);
        assertThat(impact.getHighRisk()).isTrue();
        assertThat(impact.getBlockerCode()).isNull();
        AdminEntryDeleteRequest request = deleteRequest(impact.getShortCode());
        request.setHighRiskConfirmed(true);
        adminEntryService.administrativelyDeleteEntry(legacyEntryId, request);

        assertThat(jdbcTemplate.queryForObject("SELECT deleted_flag FROM beer_entry WHERE id = ?",
                Integer.class, legacyEntryId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("100.00");
    }

    @Test
    void deletedAggregateOrderEntryKeepsCanceledPayment() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PAY-AFTER-DELETE", "删除后支付甲", "删除后支付乙", "删除后支付丙"));
        Long deletedId = batch.getEntries().get(0).getId();
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());

        asAdmin(1L);
        AdminEntryDeleteImpactVO impact = adminEntryService.getAdminEntryDeleteImpact(deletedId);
        AdminEntryDeleteRequest request = deleteRequest(impact.getShortCode());
        request.setPaymentDisposition("MANUAL_REFUNDED");
        adminEntryService.administrativelyDeleteEntry(deletedId, request);

        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_payment WHERE beer_entry_id = ?",
                String.class, deletedId)).isEqualTo(EntryPaymentStatus.REFUNDED.name());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND deleted_flag = 0 "
                        + "AND status = 'REGISTERED'",
                Integer.class, batch.getId())).isEqualTo(2);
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
                .map(name -> {
                    PortalEntrySubmitRequest entryRequest = new PortalEntrySubmitRequest();
                    entryRequest.setName(testRun + "-" + name);
                    entryRequest.setCategoryId(fixture.category().getId());
                    entryRequest.setStyle(testRun + "-风格");
                    entryRequest.setAbv(new BigDecimal("5.50"));
                    return entryRequest;
                })
                .toList());
        return request;
    }

    private AdminEntryDeleteRequest deleteRequest(String confirmationCode) {
        AdminEntryDeleteRequest request = new AdminEntryDeleteRequest();
        request.setReason("测试删除原因");
        request.setConfirmationCode(confirmationCode);
        request.setPaymentDisposition("NONE");
        request.setHighRiskConfirmed(false);
        return request;
    }

    private Long insertVoucherAsset(Long portalAccountId) {
        String filename = testRun + "-delete-voucher.pdf";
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
