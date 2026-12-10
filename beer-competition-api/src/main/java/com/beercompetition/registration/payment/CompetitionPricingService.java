package com.beercompetition.registration.payment;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.mapper.CompetitionFeeTierMapper;
import com.beercompetition.mapper.EntryPaymentMapper;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.pojo.po.CompetitionFeeTier;
import com.beercompetition.pojo.vo.QuotePriceItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 集中计算报名基础价、早鸟价和累计阶梯价。 */
@Service
@RequiredArgsConstructor
public class CompetitionPricingService {
    private static final BigDecimal ONE = BigDecimal.ONE;
    private final CompetitionFeeTierMapper tierMapper;
    private final EntryPaymentMapper entryPaymentMapper;

    public EntryPayment findFirstEntryClaim(Competition competition, Long breweryId) {
        return Integer.valueOf(1).equals(competition.getFirstEntryFree())
                ? entryPaymentMapper.findFirstEntryClaim(competition.getId(), breweryId) : null;
    }

    public PricingQuote quote(Competition competition, int existingCount, int newCount, LocalDateTime at,
                              boolean firstEntryAvailable) {
        if (competition == null || newCount < 1) {
            throw new BaseException("报名数量不正确");
        }
        if (existingCount < 0) {
            existingCount = 0;
        }
        BigDecimal base = resolveBaseAmount(competition, at);
        List<CompetitionFeeTier> tiers = loadTiers(competition.getId(), competition.getTierPricingEnabled());
        List<QuotePriceItemVO> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal tierDiscount = BigDecimal.ZERO;
        BigDecimal firstDiscount = BigDecimal.ZERO;
        BigDecimal giftDiscount = BigDecimal.ZERO;
        RegistrationPromotion promotion = RegistrationPromotion.of(competition);
        int firstFreeCount = firstEntryAvailable ? 1 : 0;
        for (int i = 0; i < newCount; i++) {
            int sequence = existingCount + i + 1;
            BigDecimal rate = resolveRate(sequence, tiers, competition.getEntryFee());
            BigDecimal amount = base.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            tierDiscount = tierDiscount.add(base.subtract(amount));
            String type = RegistrationPromotion.NONE;
            int promotionIndex = i - firstFreeCount;
            int group = base.signum() > 0 ? promotion.group(promotionIndex, newCount - firstFreeCount) : 0;
            if (i < firstFreeCount) {
                type = RegistrationPromotion.FIRST_ENTRY;
                firstDiscount = amount;
                amount = BigDecimal.ZERO.setScale(2);
            } else if (promotion.isGift(promotionIndex, group)) {
                type = RegistrationPromotion.BATCH_GIFT;
                giftDiscount = giftDiscount.add(amount);
                amount = BigDecimal.ZERO.setScale(2);
            }
            total = total.add(amount);
            items.add(QuotePriceItemVO.builder().sequence(sequence).baseAmount(base).discountRate(rate)
                    .amount(amount).promotionType(type).promotionGroup(group).build());
        }
        BigDecimal standardTotal = defaultAmount(competition.getEntryFee()).multiply(BigDecimal.valueOf(newCount));
        BigDecimal earlyBirdDiscount = standardTotal.subtract(base.multiply(BigDecimal.valueOf(newCount)));
        return new PricingQuote(existingCount, base, isEarlyBirdActive(competition, at), total,
                standardTotal.subtract(total).max(BigDecimal.ZERO), tierDiscount, earlyBirdDiscount,
                firstDiscount, giftDiscount, items);
    }

    public BigDecimal priceForSequence(Competition competition, BigDecimal baseAmount, int sequence) {
        List<CompetitionFeeTier> tiers = loadTiers(competition.getId(), competition.getTierPricingEnabled());
        BigDecimal rate = resolveRate(sequence, tiers, competition.getEntryFee());
        return defaultAmount(baseAmount).multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal resolveBaseAmount(Competition competition, LocalDateTime at) {
        if (isEarlyBirdActive(competition, at) && competition.getEarlyBirdFee() != null) {
            return competition.getEarlyBirdFee();
        }
        return defaultAmount(competition.getEntryFee());
    }

    public boolean isEarlyBirdActive(Competition competition, LocalDateTime at) {
        return competition != null && competition.getEarlyBirdFee() != null && competition.getEarlyBirdDeadline() != null
                && !at.isAfter(competition.getEarlyBirdDeadline());
    }

    private List<CompetitionFeeTier> loadTiers(Long competitionId, Integer enabled) {
        if (!Integer.valueOf(1).equals(enabled) || competitionId == null) {
            return List.of();
        }
        return tierMapper.selectList(new LambdaQueryWrapper<CompetitionFeeTier>()
                .eq(CompetitionFeeTier::getCompetitionId, competitionId)
                .eq(CompetitionFeeTier::getEnabled, 1)
                .orderByAsc(CompetitionFeeTier::getStartQuantity)
                .orderByAsc(CompetitionFeeTier::getId));
    }

    private BigDecimal resolveRate(int sequence, List<CompetitionFeeTier> tiers, BigDecimal entryFee) {
        return tiers.stream().filter(tier -> tier.getStartQuantity() != null && tier.getStartQuantity() <= sequence)
                .max(Comparator.comparing(CompetitionFeeTier::getStartQuantity))
                .map(tier -> tierDiscountRate(tier, entryFee))
                .orElse(ONE);
    }

    /**
     * 阶梯价以折后金额为准，折扣率按报名费换算；历史数据没有金额时回落到原折扣率。
     */
    private BigDecimal tierDiscountRate(CompetitionFeeTier tier, BigDecimal entryFee) {
        BigDecimal price = tier.getTierPrice();
        if (price != null && entryFee != null && entryFee.compareTo(BigDecimal.ZERO) > 0) {
            return price.divide(entryFee, 6, RoundingMode.HALF_UP);
        }
        return tier.getDiscountRate() == null ? ONE : tier.getDiscountRate();
    }

    private BigDecimal defaultAmount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public record PricingQuote(int existingCount, BigDecimal baseUnitAmount, boolean earlyBirdActive,
                               BigDecimal totalAmount, BigDecimal discountAmount, BigDecimal tierDiscountAmount,
                               BigDecimal earlyBirdDiscountAmount, BigDecimal firstEntryDiscountAmount,
                               BigDecimal giftDiscountAmount, List<QuotePriceItemVO> items) {

        public String version() {
            StringBuilder value = new StringBuilder();
            for (QuotePriceItemVO item : items) {
                value.append(item.getAmount()).append(':').append(item.getBaseAmount()).append(':')
                        .append(item.getPromotionType()).append(':').append(item.getPromotionGroup()).append('|');
            }
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(value.toString().getBytes(StandardCharsets.UTF_8)));
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
