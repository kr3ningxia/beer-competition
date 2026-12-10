package com.beercompetition.registration.payment;

import com.beercompetition.common.exception.BaseException;
import com.beercompetition.pojo.po.Competition;

import java.math.BigDecimal;

public record RegistrationPromotion(int buyQuantity, int giftQuantity) {

    public static final int MAX_BATCH_SIZE = 20;
    public static final String FIRST_ENTRY = "FIRST_ENTRY";
    public static final String BATCH_GIFT = "BATCH_GIFT";
    public static final String NONE = "NONE";

    public static RegistrationPromotion of(Competition competition) {
        return new RegistrationPromotion(quantity(competition.getBuyQuantity()), quantity(competition.getGiftQuantity()));
    }

    public static int quantity(Integer value) {
        return value == null ? 0 : value;
    }

    public static void validate(Boolean firstEntryFree, Integer buy, Integer gift, Boolean tier, BigDecimal entryFee) {
        int purchased = quantity(buy);
        int gifted = quantity(gift);
        boolean enabled = purchased != 0 || gifted != 0;
        if (enabled && (purchased < 1 || gifted < 1 || (long) purchased + gifted > MAX_BATCH_SIZE)) {
            throw new BaseException("报、送款数均须大于 0，合计不能超过 20 款");
        }
        if (enabled && Boolean.TRUE.equals(tier)) {
            throw new BaseException("阶梯报名费与报几送几只能选择一种");
        }
        if ((enabled || Boolean.TRUE.equals(firstEntryFree)) && entryFee != null && entryFee.signum() == 0) {
            throw new BaseException("免费赛事无需设置首款免费或报几送几");
        }
    }

    public int group(int index, int entryCount) {
        int size = buyQuantity + giftQuantity;
        return buyQuantity > 0 && index >= 0 && index < entryCount / size * size ? index / size + 1 : 0;
    }

    public boolean isGift(int index, int group) {
        return group > 0 && index % (buyQuantity + giftQuantity) >= buyQuantity;
    }
}
