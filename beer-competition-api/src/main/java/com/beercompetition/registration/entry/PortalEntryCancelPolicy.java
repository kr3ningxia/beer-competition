package com.beercompetition.registration.entry;

import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.PaymentOrder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 判断厂商是否可以自助取消未付款报名。取消入口和详情展示共用同一套规则。
 */
@Component
public class PortalEntryCancelPolicy {

    private static final Set<String> PAYABLE_ORDER_STATUSES = Set.of(
            PaymentOrderStatus.UNPAID.name(),
            PaymentOrderStatus.EXPIRED.name()
    );

    public CancelDecision evaluate(BeerEntry entry,
                                   Competition competition,
                                   EntryPayment payment,
                                   PaymentOrder order,
                                   LocalDateTime now) {
        if (entry == null) {
            return CancelDecision.denied("酒款不存在");
        }
        if (EntryStatus.CANCELED.name().equals(entry.getStatus())) {
            return CancelDecision.denied("报名已取消");
        }
        if (payment != null && EntryPaymentStatus.PAID.name().equals(payment.getStatus())) {
            return CancelDecision.denied("已支付报名请通过退款申请处理");
        }
        if (payment != null && EntryPaymentStatus.PENDING_CONFIRM.name().equals(payment.getStatus())) {
            return CancelDecision.denied("银行转账确认中，请先撤回转账");
        }
        if (!EntryStatus.PENDING_PAYMENT.name().equals(entry.getStatus())) {
            return CancelDecision.denied("当前酒款不能取消报名");
        }
        if (competition == null) {
            return CancelDecision.denied("赛事信息不存在");
        }
        if (!CompetitionStatus.REGISTRATION_OPEN.name().equals(competition.getStatus())) {
            return CancelDecision.denied("报名已截止，请联系主办方取消");
        }
        if (competition.getRegistrationDeadline() != null && now.isAfter(competition.getRegistrationDeadline())) {
            return CancelDecision.denied("报名已截止，请联系主办方取消");
        }
        if (payment != null && payment.getPaymentOrderId() != null) {
            if (order == null) {
                return CancelDecision.denied("统一付款订单不存在，请联系主办方");
            }
            if (PaymentOrderStatus.PENDING_CONFIRM.name().equals(order.getStatus())) {
                return CancelDecision.denied("银行转账确认中，请先撤回转账");
            }
            if (!PAYABLE_ORDER_STATUSES.contains(order.getStatus())) {
                return CancelDecision.denied("该订单已完成支付，请通过退款申请处理");
            }
        }
        return new CancelDecision(true, null);
    }

    public record CancelDecision(boolean allowed, String disabledReason) {

        public static CancelDecision denied(String reason) {
            return new CancelDecision(false, StringUtils.hasText(reason) ? reason : "当前酒款不能取消报名");
        }
    }
}
