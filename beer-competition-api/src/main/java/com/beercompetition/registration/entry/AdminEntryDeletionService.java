package com.beercompetition.registration.entry;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.beercompetition.common.context.BaseContext;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.common.exception.ResourceNotFoundException;
import com.beercompetition.competition.access.CompetitionAccessService;
import com.beercompetition.judging.scoring.EntryEvaluationDataService;
import com.beercompetition.mapper.AdminOperationLogMapper;
import com.beercompetition.mapper.BeerEntryMapper;
import com.beercompetition.mapper.BankTransferPaymentMapper;
import com.beercompetition.mapper.CompetitionMapper;
import com.beercompetition.mapper.EntryDeliveryMapper;
import com.beercompetition.mapper.EntryPaymentMapper;
import com.beercompetition.mapper.EntryRefundMapper;
import com.beercompetition.mapper.PaymentOrderItemMapper;
import com.beercompetition.mapper.PaymentOrderMapper;
import com.beercompetition.mapper.RegistrationBatchMapper;
import com.beercompetition.pojo.dto.AdminEntryBatchDeleteRequest;
import com.beercompetition.pojo.dto.AdminEntryDeleteRequest;
import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.EntryDeliveryStatus;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryRefundStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.po.AdminOperationLog;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.BankTransferPayment;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.pojo.po.EntryDelivery;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.EntryRefund;
import com.beercompetition.pojo.po.EntryScanLabel;
import com.beercompetition.pojo.po.PaymentOrder;
import com.beercompetition.pojo.po.PaymentOrderItem;
import com.beercompetition.pojo.po.RegistrationBatch;
import com.beercompetition.pojo.vo.AdminEntryDeleteImpactVO;
import com.beercompetition.pojo.vo.AdminEntryDeleteResultVO;
import com.beercompetition.registration.payment.EntryPayableDetachService;
import com.beercompetition.registration.payment.EntryPayableDetachService.DetachResult;
import com.beercompetition.service.EntryScanLabelService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 评估并执行管理端酒款删除，保持订单、批次和付款状态一致。
 *
 * <p>待支付的统一付款订单只做拆单：删除当前酒款，订单按剩余明细重算金额，其余酒款继续待支付。
 * 整单取消是独立动作，不再作为删除的副作用。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminEntryDeletionService {

    private static final String TARGET_ENTRY = "BEER_ENTRY";

    private static final String DISPOSITION_MANUAL_REFUNDED = "MANUAL_REFUNDED";

    private static final int MAX_BATCH_DELETE = 100;

    private static final Set<String> ACTIVE_REFUND_STATUSES = Set.of(
            EntryRefundStatus.REQUESTED.name(),
            EntryRefundStatus.APPROVED.name(),
            EntryRefundStatus.PROCESSING.name()
    );

    private static final Set<String> PENDING_ORDER_PAYMENT_STATUSES = Set.of(
            EntryPaymentStatus.UNPAID.name(),
            EntryPaymentStatus.EXPIRED.name()
    );

    private static final String BLOCKER_BANK_TRANSFER_PENDING = "BANK_TRANSFER_PENDING";

    private static final String BLOCKER_REFUND_IN_PROGRESS = "REFUND_IN_PROGRESS";

    private static final String BLOCKER_LABEL_MISSING = "LABEL_MISSING";

    private final AdminOperationLogMapper adminOperationLogMapper;

    private final BeerEntryMapper beerEntryMapper;

    private final BankTransferPaymentMapper bankTransferPaymentMapper;

    private final CompetitionMapper competitionMapper;

    private final EntryPaymentMapper entryPaymentMapper;

    private final EntryRefundMapper entryRefundMapper;

    private final PaymentOrderItemMapper paymentOrderItemMapper;

    private final PaymentOrderMapper paymentOrderMapper;

    private final EntryDeliveryMapper entryDeliveryMapper;

    private final RegistrationBatchMapper registrationBatchMapper;

    private final EntryScanLabelService entryScanLabelService;

    private final ObjectMapper objectMapper;

    private final EntryEvaluationDataService entryEvaluationDataService;

    private final CompetitionAccessService competitionAccessService;

    private final EntryPayableDetachService entryPayableDetachService;

    public AdminEntryDeleteImpactVO getAdminEntryDeleteImpact(Long entryId) {
        BeerEntry entry = requireEntry(entryId);
        EntryPayment payment = findEntryPayment(entryId);
        EntryDelivery delivery = findEntryDelivery(entryId);
        EntryScanLabel label = entryScanLabelService.listLatestLabels(List.of(entryId)).get(entryId);
        EntryEvaluationDataService.EntryEvaluationImpact evaluationImpact =
                entryEvaluationDataService.summarizeDeleteImpact(entryId);
        boolean resultPublished = EntryStatus.RESULT_PUBLISHED.name().equals(entry.getStatus())
                || evaluationImpact.publishedAward();
        boolean highRisk = evaluationImpact.hasEvaluationData() || resultPublished;
        PaymentOrder order = findPaymentOrder(payment);
        List<PaymentOrderItem> orderItems = listOrderItems(order);
        List<BeerEntry> orderMembers = resolveOrderMembers(orderItems);
        boolean orderAdjustRequired = order != null && payment != null
                && Set.of(PaymentOrderStatus.UNPAID.name(), PaymentOrderStatus.EXPIRED.name())
                .contains(order.getStatus())
                && PENDING_ORDER_PAYMENT_STATUSES.contains(payment.getStatus());
        DeleteBlocker blocker = resolveDeleteBlocker(payment, order, label);
        return AdminEntryDeleteImpactVO.builder()
                .entryId(entryId)
                .entryName(entry.getName())
                .shortCode(label == null ? null : label.getShortCode())
                .status(entry.getStatus())
                .paymentStatus(payment == null ? EntryPaymentStatus.UNPAID.name() : payment.getStatus())
                .payMethod(payment == null ? null : payment.getPayMethod())
                .deliveryStatus(delivery == null ? EntryDeliveryStatus.NOT_SUBMITTED.name() : delivery.getDeliveryStatus())
                .roundAssignmentCount(evaluationImpact.assignmentCount())
                .scoreSessionCount(evaluationImpact.scoreSessionCount())
                .scoreRecordCount(evaluationImpact.scoreRecordCount())
                .roundResultCount(evaluationImpact.roundResultCount())
                .awardResultCount(evaluationImpact.awardResultCount())
                .resultPublished(resultPublished)
                .highRisk(highRisk)
                .refundConfirmationRequired(payment != null && EntryPaymentStatus.PAID.name().equals(payment.getStatus()))
                .paymentOrderId(order == null ? null : order.getId())
                .paymentOrderNo(order == null ? null : order.getOrderNo())
                .paymentOrderStatus(order == null ? null : order.getStatus())
                .paymentOrderAmount(order == null ? null : order.getAmount())
                .orderMemberCount(orderMembers.size())
                .orderAdjustRequired(orderAdjustRequired)
                .remainingPayableAmount(orderAdjustRequired && order != null
                        && order.getAmount() != null && payment.getAmount() != null
                        ? order.getAmount().subtract(payment.getAmount()) : null)
                .blockerCode(blocker == null ? null : blocker.code())
                .blockerMessage(blocker == null ? null : blocker.message())
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AdminEntryDeleteResultVO administrativelyDeleteEntry(Long entryId, AdminEntryDeleteRequest request) {
        BeerEntry entry = requireEntry(entryId);
        AdminEntryDeleteImpactVO impact = getAdminEntryDeleteImpact(entryId);
        String reason = normalizeRequired(request.getReason(), "请填写删除原因");
        assertConfirmationCode(impact, request.getConfirmationCode());
        if (Boolean.TRUE.equals(impact.getHighRisk()) && !Boolean.TRUE.equals(request.getHighRiskConfirmed())) {
            throw new BaseException("该酒款已有评审或发布数据，请确认高风险删除");
        }
        assertNoDeleteBlocker(impact);

        // 1) 待支付的统一订单只做拆单，其余酒款继续待支付
        EntryPayment payment = findEntryPayment(entryId);
        DetachResult detachResult = null;
        if (payment != null && payment.getPaymentOrderId() != null
                && PENDING_ORDER_PAYMENT_STATUSES.contains(payment.getStatus())) {
            detachResult = entryPayableDetachService.detach(entry, payment, reason, "删除酒款");
            payment = findEntryPayment(entryId);
        }
        // 2) 已支付酒款或独立付款酒款沿用原有支付处理
        assertAdministrativeDeletePaymentReady(payment, request.getPaymentDisposition());

        deleteEntryData(entry, reason, impact);
        if (detachResult == null || !detachResult.inOrder()) {
            refreshRegistrationBatch(entry.getRegistrationBatchId());
        } else {
            entryPayableDetachService.refreshBatchAfterEntryRemoved(entry.getRegistrationBatchId());
        }
        return AdminEntryDeleteResultVO.builder()
                .deletedCount(1)
                .canceledMemberCount(detachResult == null ? 0 : detachResult.remainingEntryCount())
                .orderCanceled(detachResult != null && detachResult.orderCanceled())
                .remainingPayableAmount(detachResult == null ? null : detachResult.remainingAmount())
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AdminEntryDeleteResultVO administrativelyDeleteEntries(AdminEntryBatchDeleteRequest request) {
        String reason = normalizeRequired(request.getReason(), "请填写删除原因");
        List<Long> entryIds = request.getEntryIds() == null ? List.of()
                : request.getEntryIds().stream().filter(Objects::nonNull).distinct().toList();
        if (entryIds.isEmpty()) {
            throw new BaseException("请选择要删除的酒款");
        }
        if (entryIds.size() > MAX_BATCH_DELETE) {
            throw new BaseException("一次最多删除 " + MAX_BATCH_DELETE + " 款酒");
        }

        // 1) 先整体校验，避免删到一半才失败
        for (Long entryId : entryIds) {
            BeerEntry entry = requireEntry(entryId);
            if (!EntryStatus.CANCELED.name().equals(entry.getStatus())) {
                throw new BaseException("「" + entry.getName() + "」不是已取消酒款，请单独删除");
            }
            AdminEntryDeleteImpactVO impact = getAdminEntryDeleteImpact(entryId);
            if (Boolean.TRUE.equals(impact.getHighRisk())) {
                throw new BaseException("「" + entry.getName() + "」已有评审数据，请单独删除并确认高风险");
            }
            if (StringUtils.hasText(impact.getBlockerCode())) {
                throw new BaseException("「" + entry.getName() + "」" + impact.getBlockerMessage());
            }
            if (EntryPaymentStatus.PAID.name().equals(impact.getPaymentStatus())) {
                throw new BaseException("「" + entry.getName() + "」已支付，请先完成退款再删除");
            }
            if (!StringUtils.hasText(impact.getShortCode())) {
                throw new BaseException("「" + entry.getName() + "」没有可用短编号，请单独删除");
            }
        }

        // 2) 逐款删除，共用同一事务
        int deletedCount = 0;
        int canceledMemberCount = 0;
        boolean orderCanceled = false;
        for (Long entryId : entryIds) {
            AdminEntryDeleteImpactVO impact = getAdminEntryDeleteImpact(entryId);
            AdminEntryDeleteRequest singleRequest = new AdminEntryDeleteRequest();
            singleRequest.setReason(reason);
            singleRequest.setConfirmationCode(impact.getShortCode());
            singleRequest.setPaymentDisposition("NONE");
            singleRequest.setHighRiskConfirmed(false);
            AdminEntryDeleteResultVO result = administrativelyDeleteEntry(entryId, singleRequest);
            deletedCount += result.getDeletedCount() == null ? 0 : result.getDeletedCount();
            canceledMemberCount = Math.max(canceledMemberCount,
                    result.getCanceledMemberCount() == null ? 0 : result.getCanceledMemberCount());
            orderCanceled = orderCanceled || Boolean.TRUE.equals(result.getOrderCanceled());
        }
        return AdminEntryDeleteResultVO.builder()
                .deletedCount(deletedCount)
                .canceledMemberCount(canceledMemberCount)
                .orderCanceled(orderCanceled)
                .build();
    }

    private void deleteEntryData(BeerEntry entry, String reason, AdminEntryDeleteImpactVO impact) {
        entryEvaluationDataService.deleteEntryEvaluationData(entry.getId());
        entryScanLabelService.disableActiveLabel(entry.getId());
        cancelPendingPaymentForDeletedEntry(findEntryPayment(entry.getId()), reason);
        resetPublishedCompetition(entry);
        writeEntryLog("ENTRY_ADMIN_DELETE", entry.getUuid(), buildAdministrativeDeleteLogSummary(reason, impact));
        entry.setDeletedTime(LocalDateTime.now());
        entry.setDeletedByAdminId(BaseContext.getCurrentId());
        entry.setDeleteReason(reason);
        beerEntryMapper.updateById(entry);
        beerEntryMapper.deleteById(entry.getId());
    }

    private void resetPublishedCompetition(BeerEntry entry) {
        Competition competition = competitionMapper.selectById(entry.getCompetitionId());
        boolean resultPublished = EntryStatus.RESULT_PUBLISHED.name().equals(entry.getStatus())
                || (competition != null && Set.of(CompetitionStatus.PUBLISHED.name(),
                CompetitionStatus.ARCHIVED.name()).contains(competition.getStatus()));
        if (!resultPublished || competition == null
                || !Set.of(CompetitionStatus.PUBLISHED.name(), CompetitionStatus.ARCHIVED.name())
                .contains(competition.getStatus())) {
            return;
        }
        competition.setStatus(CompetitionStatus.RESULT_CONFIRMING.name());
        competitionMapper.updateById(competition);
    }

    private void assertNoDeleteBlocker(AdminEntryDeleteImpactVO impact) {
        if (StringUtils.hasText(impact.getBlockerCode())) {
            throw new BaseException(impact.getBlockerMessage());
        }
    }

    private void assertConfirmationCode(AdminEntryDeleteImpactVO impact, String confirmationCode) {
        if (!StringUtils.hasText(impact.getShortCode())) {
            throw new BaseException("该酒款没有可用短编号，无法确认删除");
        }
        String normalized = normalizeRequired(confirmationCode, "请输入酒款短编号确认");
        if (!impact.getShortCode().equalsIgnoreCase(normalized)) {
            throw new BaseException("酒款短编号不匹配");
        }
    }

    private void assertAdministrativeDeletePaymentReady(EntryPayment payment, String disposition) {
        if (payment == null || Set.of(EntryPaymentStatus.UNPAID.name(), EntryPaymentStatus.EXPIRED.name(),
                EntryPaymentStatus.CANCELED.name(), EntryPaymentStatus.REFUNDED.name()).contains(payment.getStatus())) {
            return;
        }
        if (EntryPaymentStatus.PENDING_CONFIRM.name().equals(payment.getStatus())) {
            throw new BaseException("银行转账确认中，请先在银行转账页处理该转账");
        }
        if (EntryPaymentStatus.PAID.name().equals(payment.getStatus())) {
            if (payment.getPromotionGroup() != null && payment.getPromotionGroup() > 0) {
                throw new BaseException("报送优惠酒款请先通过退款流程退出报名");
            }
            if (!DISPOSITION_MANUAL_REFUNDED.equals(disposition)) {
                throw new BaseException("已支付酒款需先完成退款，并确认退款已完成");
            }
            payment.setStatus(EntryPaymentStatus.REFUNDED.name());
            payment.setConfirmRemark("管理端删除酒款，已确认退款");
            entryPaymentMapper.updateById(payment);
            PaymentOrderItem item = findOrderItemByPaymentId(payment.getId());
            if (item != null) {
                item.setRefundedAmount(item.getAmount());
                item.setStatus(EntryPaymentStatus.REFUNDED.name());
                paymentOrderItemMapper.updateById(item);
                refreshAggregatePaymentStatus(item.getPaymentOrderId());
            }
            return;
        }
        throw new BaseException("当前支付状态不能删除酒款");
    }

    private void cancelPendingPaymentForDeletedEntry(EntryPayment payment, String reason) {
        if (payment == null || !(EntryPaymentStatus.UNPAID.name().equals(payment.getStatus())
                || EntryPaymentStatus.EXPIRED.name().equals(payment.getStatus())
                || EntryPaymentStatus.PENDING_CONFIRM.name().equals(payment.getStatus()))) {
            return;
        }
        if (payment.getBankTransferId() != null) {
            BankTransferPayment transfer = bankTransferPaymentMapper.selectById(payment.getBankTransferId());
            if (transfer != null) {
                transfer.setStatus("CANCELED");
                transfer.setAdminId(BaseContext.getCurrentId());
                transfer.setAdminNote(reason);
                transfer.setProcessedTime(LocalDateTime.now());
                bankTransferPaymentMapper.updateById(transfer);
            }
        }
        payment.setStatus(EntryPaymentStatus.CANCELED.name());
        payment.setConfirmRemark(reason);
        entryPaymentMapper.updateById(payment);
        PaymentOrderItem item = findOrderItemByPaymentId(payment.getId());
        if (item != null) {
            item.setStatus(EntryPaymentStatus.CANCELED.name());
            paymentOrderItemMapper.updateById(item);
            refreshAggregatePaymentStatus(item.getPaymentOrderId());
        }
    }

    /**
     * 只依据明细状态重算订单状态和退款金额，保留订单原始应收金额，避免破坏“订单金额 = 明细合计”。
     */
    private void refreshAggregatePaymentStatus(Long paymentOrderId) {
        if (paymentOrderId == null) {
            return;
        }
        PaymentOrder order = paymentOrderMapper.selectById(paymentOrderId);
        if (order == null) {
            return;
        }
        List<PaymentOrderItem> items = listOrderItems(order);
        BigDecimal activeAmount = items.stream()
                .filter(item -> !EntryPaymentStatus.CANCELED.name().equals(item.getStatus()))
                .map(PaymentOrderItem::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refundedAmount = items.stream().map(PaymentOrderItem::getRefundedAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        order.setRefundedAmount(refundedAmount);
        if (activeAmount.compareTo(BigDecimal.ZERO) == 0) {
            order.setStatus(PaymentOrderStatus.CANCELED.name());
        } else if (refundedAmount.compareTo(activeAmount) >= 0) {
            order.setStatus(PaymentOrderStatus.REFUNDED.name());
        } else if (refundedAmount.compareTo(BigDecimal.ZERO) > 0) {
            order.setStatus(PaymentOrderStatus.PARTIALLY_REFUNDED.name());
        }
        paymentOrderMapper.updateById(order);
    }

    private void refreshRegistrationBatch(Long registrationBatchId) {
        if (registrationBatchId == null) {
            return;
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(registrationBatchId);
        if (batch == null) {
            return;
        }
        List<BeerEntry> remaining = beerEntryMapper.selectList(new LambdaQueryWrapper<BeerEntry>()
                .eq(BeerEntry::getRegistrationBatchId, registrationBatchId));
        List<BeerEntry> activeEntries = remaining.stream()
                .filter(item -> !EntryStatus.CANCELED.name().equals(item.getStatus()))
                .toList();
        BigDecimal totalAmount = activeEntries.stream()
                .map(item -> findEntryPayment(item.getId()))
                .filter(Objects::nonNull)
                .map(EntryPayment::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        batch.setEntryCount(activeEntries.size());
        batch.setTotalAmount(totalAmount);
        if (remaining.isEmpty()) {
            batch.setStatus("CANCELED");
        }
        registrationBatchMapper.updateById(batch);
    }

    private DeleteBlocker resolveDeleteBlocker(EntryPayment payment,
                                               PaymentOrder order,
                                               EntryScanLabel label) {
        if (hasActiveRefund(payment == null ? null : payment.getBeerEntryId())) {
            return new DeleteBlocker(BLOCKER_REFUND_IN_PROGRESS, "该酒款有未结退款申请，请先在退款处理中完成或驳回");
        }
        if (payment != null && payment.getPaymentOrderId() != null
                && (EntryPaymentStatus.PENDING_CONFIRM.name().equals(payment.getStatus())
                || (order != null && PaymentOrderStatus.PENDING_CONFIRM.name().equals(order.getStatus())))) {
            return new DeleteBlocker(BLOCKER_BANK_TRANSFER_PENDING,
                    "该订单正在等待转账确认，请先在银行转账页确认到账或驳回");
        }
        if (label == null) {
            return new DeleteBlocker(BLOCKER_LABEL_MISSING, "该酒款没有可用标签，无法核对短编号");
        }
        return null;
    }

    private boolean hasActiveRefund(Long beerEntryId) {
        if (beerEntryId == null) {
            return false;
        }
        EntryRefund refund = entryRefundMapper.selectOne(new LambdaQueryWrapper<EntryRefund>()
                .eq(EntryRefund::getBeerEntryId, beerEntryId)
                .orderByDesc(EntryRefund::getId)
                .last("LIMIT 1"));
        return refund != null && ACTIVE_REFUND_STATUSES.contains(refund.getStatus());
    }

    private PaymentOrder findPaymentOrder(EntryPayment payment) {
        if (payment == null || payment.getPaymentOrderId() == null) {
            return null;
        }
        return paymentOrderMapper.selectById(payment.getPaymentOrderId());
    }

    private List<PaymentOrderItem> listOrderItems(PaymentOrder order) {
        if (order == null || order.getId() == null) {
            return List.of();
        }
        return paymentOrderItemMapper.selectList(new LambdaQueryWrapper<PaymentOrderItem>()
                .eq(PaymentOrderItem::getPaymentOrderId, order.getId())
                .orderByAsc(PaymentOrderItem::getId));
    }

    private List<BeerEntry> resolveOrderMembers(List<PaymentOrderItem> items) {
        List<Long> entryIds = items.stream().map(PaymentOrderItem::getBeerEntryId)
                .filter(Objects::nonNull).toList();
        if (entryIds.isEmpty()) {
            return List.of();
        }
        Map<Long, BeerEntry> entryById = new LinkedHashMap<>();
        beerEntryMapper.selectBatchIds(new LinkedHashSet<>(entryIds))
                .forEach(entry -> entryById.put(entry.getId(), entry));
        return entryIds.stream().map(entryById::get).filter(Objects::nonNull).toList();
    }

    private PaymentOrderItem findOrderItemByPaymentId(Long entryPaymentId) {
        if (entryPaymentId == null) {
            return null;
        }
        return paymentOrderItemMapper.selectOne(new LambdaQueryWrapper<PaymentOrderItem>()
                .eq(PaymentOrderItem::getEntryPaymentId, entryPaymentId)
                .last("LIMIT 1"));
    }

    private String buildAdministrativeDeleteLogSummary(String reason, AdminEntryDeleteImpactVO impact) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reason", reason);
        if (impact != null) {
            payload.put("paymentStatus", impact.getPaymentStatus());
            payload.put("roundAssignments", impact.getRoundAssignmentCount());
            payload.put("scoreRecords", impact.getScoreRecordCount());
            payload.put("roundResults", impact.getRoundResultCount());
            payload.put("awards", impact.getAwardResultCount());
            payload.put("resultPublished", impact.getResultPublished());
            if (impact.getPaymentOrderId() != null) {
                payload.put("paymentOrderId", impact.getPaymentOrderId());
            }
        }
        return writeObjectJson(payload, "保存删除记录失败");
    }

    private void writeEntryLog(String action, String targetPublicId, String summary) {
        Long adminId = BaseContext.getCurrentId();
        if (adminId == null) {
            return;
        }
        adminOperationLogMapper.insert(AdminOperationLog.builder()
                .adminUserId(adminId)
                .action(action)
                .targetType(TARGET_ENTRY)
                .targetPublicId(targetPublicId)
                .summary(summary)
                .build());
    }

    private EntryPayment findEntryPayment(Long beerEntryId) {
        return entryPaymentMapper.selectOne(new LambdaQueryWrapper<EntryPayment>()
                .eq(EntryPayment::getBeerEntryId, beerEntryId)
                .last("LIMIT 1"));
    }

    private EntryDelivery findEntryDelivery(Long beerEntryId) {
        return entryDeliveryMapper.selectOne(new LambdaQueryWrapper<EntryDelivery>()
                .eq(EntryDelivery::getBeerEntryId, beerEntryId)
                .last("LIMIT 1"));
    }

    private BeerEntry requireEntry(Long entryId) {
        BeerEntry entry = beerEntryMapper.selectById(entryId);
        if (entry == null) {
            throw new ResourceNotFoundException("酒款不存在");
        }
        competitionAccessService.requireCompetitionAccess(entry.getCompetitionId());
        return entry;
    }

    private String normalizeRequired(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new BaseException(message);
        }
        return value.trim();
    }

    private String writeObjectJson(Object value, String errorMessage) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BaseException(errorMessage);
        }
    }

    private record DeleteBlocker(String code, String message) {
    }
}
