package com.beercompetition.service;

import com.beercompetition.common.exception.BaseException;
import com.beercompetition.pojo.dto.PortalEntryBatchSubmitRequest;
import com.beercompetition.pojo.dto.PortalEntrySubmitRequest;
import com.beercompetition.pojo.dto.PortalPaymentOrderBankTransferRequest;
import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.registration.entry.PortalEntryService;
import com.beercompetition.testsupport.BeerCompetitionTestData;
import com.beercompetition.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 厂商端未付款自助取消：只影响当前酒款，截止时间与转账状态受控。
 */
class PortalEntryCancelIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BeerCompetitionTestData testData;

    @Autowired
    private RegistrationBatchService registrationBatchService;

    @Autowired
    private BatchPaymentService batchPaymentService;

    @Autowired
    private BankTransferPaymentService bankTransferPaymentService;

    @Autowired
    private PortalEntryService portalEntryService;

    @Test
    void cancelOneOfThreeKeepsOthersPendingAndIsIdempotent() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-ONE", "取消甲", "保留乙", "保留丙"));
        Long canceledId = batch.getEntries().get(0).getId();
        batchPaymentService.createNativePayment(batch.getPaymentOrderId());

        var before = portalEntryService.getPortalEntry(canceledId);
        assertThat(before.getCanCancel()).isTrue();
        assertThat(before.getPayment().getPaymentOrderMemberCount()).isEqualTo(3);

        var canceled = portalEntryService.cancelPortalEntry(canceledId);
        assertThat(canceled.getStatus()).isEqualTo(EntryStatus.CANCELED.name());
        assertThat(canceled.getCanCancel()).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM entry_payment WHERE beer_entry_id = ?",
                String.class, canceledId)).isEqualTo(EntryPaymentStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("200.00");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.UNPAID.name());
        assertThat(jdbcTemplate.queryForObject("SELECT code_url FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT entry_count FROM registration_batch WHERE id = ?",
                Integer.class, batch.getId())).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM beer_entry WHERE registration_batch_id = ? AND status = 'PENDING_PAYMENT'",
                Integer.class, batch.getId())).isEqualTo(2);

        // 重复取消保持幂等
        var repeated = portalEntryService.cancelPortalEntry(canceledId);
        assertThat(repeated.getStatus()).isEqualTo(EntryStatus.CANCELED.name());
    }

    @Test
    void cancelLastEntryClosesOrderAndBatch() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-LAST", "唯一酒款"));
        Long entryId = batch.getEntries().get(0).getId();

        portalEntryService.cancelPortalEntry(entryId);

        assertThat(jdbcTemplate.queryForObject("SELECT status FROM payment_order WHERE id = ?",
                String.class, batch.getPaymentOrderId())).isEqualTo(PaymentOrderStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM registration_batch WHERE id = ?",
                String.class, batch.getId())).isEqualTo("CANCELED");
        assertThat(jdbcTemplate.queryForObject("SELECT entry_count FROM registration_batch WHERE id = ?",
                Integer.class, batch.getId())).isZero();
    }

    @Test
    void pendingBankTransferMustBeWithdrawnBeforeCancel() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-TRANSFER", "转账甲", "转账乙"));

        PortalPaymentOrderBankTransferRequest transferRequest = new PortalPaymentOrderBankTransferRequest();
        transferRequest.setPayerName("厂商付款账户");
        transferRequest.setVoucherAssetId(insertVoucherAsset(fixture.portalA().account().getId()));
        var transfer = bankTransferPaymentService.submitPortalOrderTransfer(batch.getPaymentOrderId(), transferRequest);
        Long entryId = batch.getEntries().get(0).getId();

        assertThatThrownBy(() -> portalEntryService.cancelPortalEntry(entryId))
                .isInstanceOf(BaseException.class)
                .hasMessageContaining("银行转账确认中");

        bankTransferPaymentService.cancelPortalTransfer(transfer.getId());
        var canceled = portalEntryService.cancelPortalEntry(entryId);
        assertThat(canceled.getStatus()).isEqualTo(EntryStatus.CANCELED.name());
        assertThat(jdbcTemplate.queryForObject("SELECT amount FROM payment_order WHERE id = ?",
                BigDecimal.class, batch.getPaymentOrderId())).isEqualByComparingTo("100.00");
    }

    @Test
    void closedRegistrationRejectsPortalCancel() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-CLOSED", "截止后取消"));
        Long entryId = batch.getEntries().get(0).getId();
        jdbcTemplate.update("UPDATE competition SET status = ? WHERE id = ?",
                CompetitionStatus.REGISTRATION_CLOSED.name(), fixture.competition().getId());

        var detail = portalEntryService.getPortalEntry(entryId);
        assertThat(detail.getCanCancel()).isFalse();
        assertThat(detail.getCancelDisabledReason()).contains("报名已截止");

        assertThatThrownBy(() -> portalEntryService.cancelPortalEntry(entryId))
                .isInstanceOf(BaseException.class)
                .hasMessageContaining("报名已截止");
    }

    @Test
    void paidEntryCannotCancelAndPointsToRefund() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        var batch = registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-PAID", "已支付酒款"));
        Long entryId = batch.getEntries().get(0).getId();
        batchPaymentService.simulatePayment(batch.getPaymentOrderId());

        var detail = portalEntryService.getPortalEntry(entryId);
        assertThat(detail.getCanCancel()).isFalse();
        assertThat(detail.getCancelDisabledReason()).contains("退款申请");

        assertThatThrownBy(() -> portalEntryService.cancelPortalEntry(entryId))
                .isInstanceOf(BaseException.class)
                .hasMessageContaining("退款申请");
    }

    @Test
    void entryListExposesCancelAvailability() {
        BeerCompetitionTestData.Fixture fixture = openFixture();
        asPortal(fixture.portalA().account().getId());
        registrationBatchService.submit(fixture.competition().getId(),
                batchRequest(fixture, "PORTAL-CANCEL-LIST", "列表甲", "列表乙"));

        var entries = portalEntryService.listPortalEntries().stream()
                .filter(entry -> entry.getName() != null && entry.getName().startsWith(testRun + "-列表"))
                .toList();
        assertThat(entries).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.getCanCancel()).isTrue();
            assertThat(entry.getPayment().getPaymentOrderMemberCount()).isEqualTo(2);
        });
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

    private Long insertVoucherAsset(Long portalAccountId) {
        String filename = testRun + "-portal-cancel-voucher.pdf";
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
