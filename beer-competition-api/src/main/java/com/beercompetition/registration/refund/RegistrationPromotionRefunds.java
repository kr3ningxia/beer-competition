package com.beercompetition.registration.refund;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.mapper.BeerEntryMapper;
import com.beercompetition.mapper.EntryPaymentMapper;
import com.beercompetition.mapper.EntryRefundMapper;
import com.beercompetition.mapper.PaymentOrderItemMapper;
import com.beercompetition.mapper.PaymentOrderMapper;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryRefundStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.EntryRefund;
import com.beercompetition.pojo.po.PaymentOrder;
import com.beercompetition.pojo.po.PaymentOrderItem;
import com.beercompetition.pojo.vo.RefundPreviewVO.RelatedGift;
import com.beercompetition.registration.payment.RegistrationPromotion;
import com.beercompetition.service.EntryScanLabelService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RegistrationPromotionRefunds {

    private final BeerEntryMapper beerEntryMapper;
    private final EntryPaymentMapper entryPaymentMapper;
    private final EntryRefundMapper entryRefundMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final PaymentOrderItemMapper paymentOrderItemMapper;
    private final EntryScanLabelService entryScanLabelService;

    public void lockOrder(EntryPayment payment) {
        if (payment != null && payment.getPaymentOrderId() != null) {
            paymentOrderMapper.selectOne(new LambdaQueryWrapper<PaymentOrder>()
                    .eq(PaymentOrder::getId, payment.getPaymentOrderId()).last("FOR UPDATE"));
        }
    }

    public List<RelatedGift> relatedGifts(EntryPayment payment) {
        if (payment.getPaymentOrderId() == null || payment.getPromotionGroup() == null || payment.getPromotionGroup() <= 0) {
            return List.of();
        }
        List<EntryPayment> group = entryPaymentMapper.selectList(new LambdaQueryWrapper<EntryPayment>()
                .eq(EntryPayment::getPaymentOrderId, payment.getPaymentOrderId())
                .eq(EntryPayment::getPromotionGroup, payment.getPromotionGroup())
                .eq(EntryPayment::getStatus, EntryPaymentStatus.PAID.name())
                .orderByAsc(EntryPayment::getId));
        List<Long> otherEntries = group.stream().map(EntryPayment::getBeerEntryId)
                .filter(id -> !id.equals(payment.getBeerEntryId())).toList();
        if (!otherEntries.isEmpty() && entryRefundMapper.selectCount(new LambdaQueryWrapper<EntryRefund>()
                .in(EntryRefund::getBeerEntryId, otherEntries)
                .in(EntryRefund::getStatus, EntryRefundStatus.REQUESTED.name(), EntryRefundStatus.APPROVED.name(),
                        EntryRefundStatus.PROCESSING.name(), EntryRefundStatus.FAILED.name())) > 0) {
            throw new BaseException("同组酒款有退款待处理，请处理完成后再申请");
        }
        if (RegistrationPromotion.BATCH_GIFT.equals(payment.getPromotionType())) {
            return List.of();
        }
        List<RelatedGift> gifts = new ArrayList<>();
        for (EntryPayment member : group) {
            if (!RegistrationPromotion.BATCH_GIFT.equals(member.getPromotionType())) {
                continue;
            }
            BeerEntry gift = beerEntryMapper.selectById(member.getBeerEntryId());
            if (gift == null || !EntryStatus.REGISTERED.name().equals(gift.getStatus())) {
                throw new BaseException("同组赠送酒款已入库或已进入评审，暂不能取消对应的收费酒款");
            }
            gifts.add(new RelatedGift(gift.getId(), gift.getName()));
        }
        return gifts;
    }

    public boolean hasPendingGiftExit(EntryPayment payment) {
        return payment != null && RegistrationPromotion.BATCH_GIFT.equals(payment.getPromotionType())
                && entryRefundMapper.selectCount(new LambdaQueryWrapper<EntryRefund>()
                .apply("FIND_IN_SET({0}, related_gift_entry_ids) > 0", payment.getBeerEntryId())
                .in(EntryRefund::getStatus, EntryRefundStatus.REQUESTED.name(), EntryRefundStatus.APPROVED.name(),
                        EntryRefundStatus.PROCESSING.name(), EntryRefundStatus.FAILED.name())) > 0;
    }

    public void cancelRelatedGifts(EntryRefund refund, EntryPayment payment) {
        if (refund.getRelatedGiftEntryIds() == null || refund.getRelatedGiftEntryIds().isBlank()) {
            return;
        }
        for (String id : refund.getRelatedGiftEntryIds().split(",")) {
            BeerEntry gift = beerEntryMapper.selectById(Long.valueOf(id));
            if (gift == null || EntryStatus.CANCELED.name().equals(gift.getStatus())) {
                continue;
            }
            EntryPayment giftPayment = entryPaymentMapper.selectOne(new LambdaQueryWrapper<EntryPayment>()
                    .eq(EntryPayment::getBeerEntryId, gift.getId())
                    .eq(EntryPayment::getPaymentOrderId, payment.getPaymentOrderId())
                    .eq(EntryPayment::getPromotionType, RegistrationPromotion.BATCH_GIFT));
            if (giftPayment == null) {
                throw new BaseException("赠送酒款付款记录不存在");
            }
            giftPayment.setStatus(EntryPaymentStatus.REFUNDED.name());
            entryPaymentMapper.updateById(giftPayment);
            PaymentOrderItem item = paymentOrderItemMapper.selectOne(new LambdaQueryWrapper<PaymentOrderItem>()
                    .eq(PaymentOrderItem::getEntryPaymentId, giftPayment.getId()));
            if (item != null) {
                item.setStatus(EntryPaymentStatus.REFUNDED.name());
                paymentOrderItemMapper.updateById(item);
            }
            gift.setStatus(EntryStatus.CANCELED.name());
            beerEntryMapper.updateById(gift);
            entryScanLabelService.disableActiveLabel(gift.getId());
        }
    }
}
