package com.beercompetition.registration.payment;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.beercompetition.common.context.BaseContext;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.mapper.AdminOperationLogMapper;
import com.beercompetition.mapper.CompetitionMapper;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.service.BatchPaymentService;
import com.beercompetition.mapper.EntryPaymentMapper;
import com.beercompetition.mapper.PaymentOrderItemMapper;
import com.beercompetition.mapper.PaymentOrderMapper;
import com.beercompetition.mapper.RegistrationBatchMapper;
import com.beercompetition.pay.WechatPayClient;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.po.AdminOperationLog;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.PaymentOrder;
import com.beercompetition.pojo.po.PaymentOrderItem;
import com.beercompetition.pojo.po.RegistrationBatch;
import com.beercompetition.properties.WechatPayProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 把单款酒从待支付的统一付款订单中拆出，并按剩余明细重算订单与批次金额。
 *
 * <p>拆单只处理未支付的订单。已支付订单走退款流程，转账确认中的订单必须先驳回转账。
 * 拆单会关闭旧微信支付单并清空支付码，厂商再次付款时会按新金额生成新的支付单。</p>
 */
@Service
@RequiredArgsConstructor
public class EntryPayableDetachService {

    private static final Set<String> WECHAT_TERMINAL_STATES = Set.of("CLOSED", "REVOKED", "PAYERROR");

    private static final String TARGET_ORDER = "PAYMENT_ORDER";

    private final PaymentOrderMapper paymentOrderMapper;

    private final PaymentOrderItemMapper paymentOrderItemMapper;

    private final EntryPaymentMapper entryPaymentMapper;

    private final RegistrationBatchMapper registrationBatchMapper;

    private final AdminOperationLogMapper adminOperationLogMapper;

    private final WechatPayClient wechatPayClient;

    private final WechatPayProperties wechatPayProperties;

    private final ObjectMapper objectMapper;
    private final CompetitionMapper competitionMapper;
    private final BatchPaymentService batchPaymentService;

    public CancelPreview preview(BeerEntry entry, EntryPayment payment) {
        if (payment == null || payment.getPaymentOrderId() == null) {
            return new CancelPreview(0, BigDecimal.ZERO);
        }
        List<PaymentOrderItem> items = listItems(payment.getPaymentOrderId());
        List<Adjustment> adjustments = adjustmentPlan(entry, payment, items, false);
        return new CancelPreview(adjustments.size(), adjustedAmount(adjustments));
    }

    @Transactional(rollbackFor = Exception.class)
    public DetachResult detach(BeerEntry entry, EntryPayment payment, String reason, String logAction) {
        return detach(entry, payment, reason, logAction, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public DetachResult detach(BeerEntry entry, EntryPayment payment, String reason, String logAction,
                               BigDecimal expectedRemainingAmount) {
        if (payment == null) {
            return DetachResult.standalone();
        }
        if (payment.getPaymentOrderId() == null) {
            markPaymentCanceled(payment, reason);
            return DetachResult.standalone();
        }

        // 1) 锁定订单，复核订单与明细状态
        PaymentOrder order = lockOrder(payment.getPaymentOrderId());
        if (order == null) {
            markPaymentCanceled(payment, reason);
            return DetachResult.standalone();
        }
        List<PaymentOrderItem> items = paymentOrderItemMapper.selectList(new LambdaQueryWrapper<PaymentOrderItem>()
                .eq(PaymentOrderItem::getPaymentOrderId, order.getId())
                .orderByAsc(PaymentOrderItem::getId).last("FOR UPDATE"));
        payment = entryPaymentMapper.selectOne(new LambdaQueryWrapper<EntryPayment>()
                .eq(EntryPayment::getId, payment.getId()).last("FOR UPDATE"));
        Long entryPaymentId = payment.getId();
        PaymentOrderItem currentItem = items.stream()
                .filter(item -> Objects.equals(item.getEntryPaymentId(), entryPaymentId))
                .findFirst()
                .orElse(null);
        if (currentItem == null) {
            // 历史订单没有明细行，只取消该酒款付款，不改订单金额
            markPaymentCanceled(payment, reason);
            writeAdjustLog(entry, order, order.getAmount(), order.getAmount(), 0, reason, logAction);
            return new DetachResult(true, false, countActiveItems(items),
                    order.getAmount(), order.getAmount(), false);
        }

        BigDecimal previousAmount = order.getAmount();
        boolean alreadyDetached = EntryPaymentStatus.CANCELED.name().equals(currentItem.getStatus())
                && EntryPaymentStatus.CANCELED.name().equals(payment.getStatus());
        if (alreadyDetached) {
            return new DetachResult(true, PaymentOrderStatus.CANCELED.name().equals(order.getStatus()),
                    countActiveItems(items), order.getAmount(), previousAmount, false);
        }

        // 2) 已取消订单只补齐明细状态，不再改金额
        if (PaymentOrderStatus.CANCELED.name().equals(order.getStatus())) {
            cancelItemAndPayment(currentItem, payment, reason);
            writeAdjustLog(entry, order, previousAmount, previousAmount, countActiveItems(items), reason, logAction);
            return new DetachResult(true, true, countActiveItems(items), previousAmount, previousAmount, false);
        }

        assertOrderDetachable(order);
        List<Adjustment> adjustments = adjustmentPlan(entry, payment, items, true);
        BigDecimal remainingAmount = adjustedAmount(adjustments);
        if (expectedRemainingAmount != null && remainingAmount.compareTo(expectedRemainingAmount) != 0) {
            throw new BaseException("订单金额已变化，请重新确认取消报名");
        }
        closeWechatPaymentIfNeeded(order);

        // 3) 取消当前明细，按锁定价格重新分配剩余酒款的优惠。
        cancelItemAndPayment(currentItem, payment, reason);
        List<PaymentOrderItem> remainingItems = adjustments.stream().map(this::applyAdjustment).toList();
        order.setAmount(remainingAmount);
        clearPaymentChannel(order, remainingItems.isEmpty());
        if (remainingItems.isEmpty()) {
            order.setStatus(PaymentOrderStatus.CANCELED.name());
            order.setWechatTradeStateDesc("订单已取消");
        } else if (remainingAmount.signum() == 0) {
            order.setStatus(PaymentOrderStatus.UNPAID.name());
        }
        paymentOrderMapper.updateById(order);

        // 4) 同步批次口径并记录金额调整
        refreshBatch(order, remainingItems);
        if (!remainingItems.isEmpty() && remainingAmount.signum() == 0) {
            batchPaymentService.confirmZeroAmountOrder(order.getId());
        }
        writeAdjustLog(entry, order, previousAmount, remainingAmount, remainingItems.size(), reason, logAction);
        return new DetachResult(true, remainingItems.isEmpty(), remainingItems.size(),
                remainingAmount, previousAmount, !sameAmount(previousAmount, remainingAmount));
    }

    /**
     * 取消整单后按有效明细刷新批次数量与金额，供删除流程复用。
     */
    @Transactional(rollbackFor = Exception.class)
    public void refreshBatchAfterEntryRemoved(Long registrationBatchId) {
        if (registrationBatchId == null) {
            return;
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(registrationBatchId);
        if (batch == null) {
            return;
        }
        PaymentOrder order = paymentOrderMapper.selectOne(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getRegistrationBatchId, registrationBatchId)
                .orderByDesc(PaymentOrder::getId)
                .last("LIMIT 1"));
        if (order == null) {
            return;
        }
        List<PaymentOrderItem> items = listItems(order.getId());
        refreshBatch(order, items.stream()
                .filter(item -> !EntryPaymentStatus.CANCELED.name().equals(item.getStatus()))
                .toList());
    }

    private List<Adjustment> adjustmentPlan(BeerEntry entry, EntryPayment removed, List<PaymentOrderItem> items,
                                            boolean lockPayments) {
        List<PaymentOrderItem> remaining = items.stream()
                .filter(item -> !Objects.equals(item.getEntryPaymentId(), removed.getId()))
                .filter(item -> !EntryPaymentStatus.CANCELED.name().equals(item.getStatus()))
                .toList();
        Competition competition = competitionMapper.selectById(entry.getCompetitionId());
        RegistrationPromotion promotion = RegistrationPromotion.of(competition);
        if (remaining.isEmpty() || (promotion.buyQuantity() == 0 && !Integer.valueOf(1).equals(competition.getFirstEntryFree()))) {
            return remaining.stream().map(item -> new Adjustment(item, null, item.getAmount(), null, 0)).toList();
        }

        List<Long> paymentIds = remaining.stream().map(PaymentOrderItem::getEntryPaymentId).toList();
        Map<Long, EntryPayment> payments = new LinkedHashMap<>();
        List<EntryPayment> storedPayments = entryPaymentMapper.selectList(new LambdaQueryWrapper<EntryPayment>()
                .in(EntryPayment::getId, paymentIds).orderByAsc(EntryPayment::getId).last(lockPayments, "FOR UPDATE"));
        storedPayments.forEach(payment -> payments.put(payment.getId(), payment));
        boolean firstFree = RegistrationPromotion.FIRST_ENTRY.equals(removed.getPromotionType())
                || storedPayments.stream().anyMatch(p -> RegistrationPromotion.FIRST_ENTRY.equals(p.getPromotionType()));
        int firstCount = firstFree ? 1 : 0;
        List<Adjustment> changes = new ArrayList<>();
        for (int i = 0; i < remaining.size(); i++) {
            PaymentOrderItem item = remaining.get(i);
            EntryPayment payment = payments.get(item.getEntryPaymentId());
            if (payment == null) {
                throw new BaseException("订单酒款缺少付款记录");
            }
            BigDecimal base = item.getPricingBaseAmount() == null ? item.getAmount() : item.getPricingBaseAmount();
            BigDecimal rate = item.getDiscountRate() == null ? BigDecimal.ONE : item.getDiscountRate();
            BigDecimal amount = base.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            int group = base.signum() > 0 ? promotion.group(i - firstCount, remaining.size() - firstCount) : 0;
            String type = i < firstCount ? RegistrationPromotion.FIRST_ENTRY
                    : promotion.isGift(i - firstCount, group) ? RegistrationPromotion.BATCH_GIFT : RegistrationPromotion.NONE;
            changes.add(new Adjustment(item, payment, RegistrationPromotion.NONE.equals(type) ? amount : BigDecimal.ZERO,
                    type, group));
        }
        return changes;
    }

    private BigDecimal adjustedAmount(List<Adjustment> adjustments) {
        return adjustments.stream().map(Adjustment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private PaymentOrderItem applyAdjustment(Adjustment change) {
        PaymentOrderItem item = change.item();
        if (change.payment() != null) {
            EntryPayment payment = change.payment();
            payment.setAmount(change.amount());
            payment.setPromotionType(change.type());
            payment.setPromotionGroup(change.group());
            entryPaymentMapper.updateById(payment);
            item.setAmount(change.amount());
            paymentOrderItemMapper.updateById(item);
        }
        return item;
    }

    private record Adjustment(PaymentOrderItem item, EntryPayment payment, BigDecimal amount, String type, int group) {
    }

    public record CancelPreview(int remainingCount, BigDecimal remainingAmount) {
    }

    private void assertOrderDetachable(PaymentOrder order) {
        if (PaymentOrderStatus.PENDING_CONFIRM.name().equals(order.getStatus())) {
            throw new BaseException("该订单正在等待转账确认，请先确认到账或驳回转账");
        }
        if (!Set.of(PaymentOrderStatus.UNPAID.name(), PaymentOrderStatus.EXPIRED.name())
                .contains(order.getStatus())) {
            throw new BaseException("该订单已完成支付，请按退款流程处理");
        }
    }

    /**
     * 未支付的微信订单先查单再关单，避免旧支付码按旧金额完成支付。
     */
    private void closeWechatPaymentIfNeeded(PaymentOrder order) {
        if (!wechatPayProperties.isWechatMode() || !StringUtils.hasText(order.getOutTradeNo())) {
            return;
        }
        if (PaymentOrderStatus.EXPIRED.name().equals(order.getStatus())) {
            // 已过期订单的微信支付单已到时间上限，不再发起远程关单
            return;
        }
        if (WECHAT_TERMINAL_STATES.contains(order.getWechatTradeState())) {
            return;
        }
        WechatPayClient.PaymentQueryResult result;
        try {
            result = wechatPayClient.queryPayment(order.getOutTradeNo());
        } catch (RuntimeException ex) {
            throw new BaseException("暂时无法核对微信支付状态，请稍后重试或先处理该支付单");
        }
        if ("SUCCESS".equals(result.tradeState())) {
            throw new BaseException("该订单已完成支付，请刷新后按退款流程处理");
        }
        if (!WECHAT_TERMINAL_STATES.contains(result.tradeState())) {
            try {
                wechatPayClient.closePayment(order.getOutTradeNo());
            } catch (RuntimeException ex) {
                throw new BaseException("暂时无法关闭原微信支付单，请稍后重试");
            }
        }
        order.setWechatTradeState("CLOSED");
        order.setWechatTradeStateDesc("订单金额调整，原支付码已失效");
        order.setLastQueryTime(LocalDateTime.now());
    }

    private void clearPaymentChannel(PaymentOrder order, boolean orderCanceled) {
        String description = orderCanceled ? "订单已取消" : "订单金额调整，原支付码已失效";
        LocalDateTime now = LocalDateTime.now();
        order.setOutTradeNo(null);
        order.setCodeUrl(null);
        order.setExpireTime(null);
        order.setWechatTradeState("CLOSED");
        order.setWechatTradeStateDesc(description);
        order.setLastQueryTime(now);
        // 实体更新会跳过 null 字段，支付渠道字段需要用显式 set 清空
        paymentOrderMapper.update(null, new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .set(PaymentOrder::getOutTradeNo, null)
                .set(PaymentOrder::getCodeUrl, null)
                .set(PaymentOrder::getExpireTime, null)
                .set(PaymentOrder::getWechatTradeState, "CLOSED")
                .set(PaymentOrder::getWechatTradeStateDesc, description)
                .set(PaymentOrder::getLastQueryTime, now));
    }

    private void cancelItemAndPayment(PaymentOrderItem item, EntryPayment payment, String reason) {
        item.setStatus(EntryPaymentStatus.CANCELED.name());
        paymentOrderItemMapper.updateById(item);
        markPaymentCanceled(payment, reason);
    }

    private void markPaymentCanceled(EntryPayment payment, String reason) {
        payment.setStatus(EntryPaymentStatus.CANCELED.name());
        if (StringUtils.hasText(reason)) {
            payment.setConfirmRemark(reason);
        }
        entryPaymentMapper.updateById(payment);
    }

    private void refreshBatch(PaymentOrder order, List<PaymentOrderItem> activeItems) {
        if (order.getRegistrationBatchId() == null) {
            return;
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(order.getRegistrationBatchId());
        if (batch == null) {
            return;
        }
        batch.setEntryCount(activeItems.size());
        batch.setTotalAmount(sumAmount(activeItems));
        if (activeItems.isEmpty()) {
            batch.setStatus("CANCELED");
        }
        registrationBatchMapper.updateById(batch);
    }

    private int countActiveItems(List<PaymentOrderItem> items) {
        return (int) items.stream()
                .filter(item -> !EntryPaymentStatus.CANCELED.name().equals(item.getStatus()))
                .count();
    }

    private BigDecimal sumAmount(List<PaymentOrderItem> items) {
        return items.stream()
                .map(PaymentOrderItem::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean sameAmount(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }

    private PaymentOrder lockOrder(Long orderId) {
        return paymentOrderMapper.selectOne(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, orderId)
                .last("LIMIT 1 FOR UPDATE"));
    }

    private List<PaymentOrderItem> listItems(Long orderId) {
        return paymentOrderItemMapper.selectList(new LambdaQueryWrapper<PaymentOrderItem>()
                .eq(PaymentOrderItem::getPaymentOrderId, orderId)
                .orderByAsc(PaymentOrderItem::getId));
    }

    private void writeAdjustLog(BeerEntry entry, PaymentOrder order, BigDecimal before, BigDecimal after,
                                int remainingCount, String reason, String logAction) {
        Long operatorId = BaseContext.getCurrentId();
        if (operatorId == null || order == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", logAction);
        payload.put("entryName", entry == null ? null : entry.getName());
        payload.put("reason", StringUtils.hasText(reason) ? reason : "");
        payload.put("amountBefore", before);
        payload.put("amountAfter", after);
        payload.put("remainingEntryCount", remainingCount);
        String summary;
        try {
            summary = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            summary = "统一订单金额调整";
        }
        adminOperationLogMapper.insert(AdminOperationLog.builder()
                .adminUserId(operatorId)
                .competitionId(entry == null ? null : entry.getCompetitionId())
                .action("PAYMENT_ORDER_ADJUST")
                .targetType(TARGET_ORDER)
                .targetPublicId(order.getOrderNo())
                .summary(summary)
                .build());
    }

    public record DetachResult(boolean inOrder,
                               boolean orderCanceled,
                               int remainingEntryCount,
                               BigDecimal remainingAmount,
                               BigDecimal previousAmount,
                               boolean amountChanged) {

        public static DetachResult standalone() {
            return new DetachResult(false, false, 0, null, null, false);
        }
    }
}
