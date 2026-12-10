package com.beercompetition.pojo.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class RegistrationBatchQuoteVO {

    private Long competitionId;
    private Integer entryCount;
    private BigDecimal unitAmount;
    private BigDecimal standardUnitAmount;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private Integer existingEntryCount;
    private BigDecimal earlyBirdUnitAmount;
    private BigDecimal tierDiscountAmount;
    private BigDecimal earlyBirdDiscountAmount;
    private BigDecimal firstEntryDiscountAmount;
    private BigDecimal giftDiscountAmount;
    private Long firstEntryReservedBatchId;
    private Long firstEntryReservedOrderId;
    private String pricingVersion;
    private List<QuotePriceItemVO> priceItems;
    private Boolean earlyBirdActive;
    private LocalDateTime earlyBirdDeadline;
    private LocalDateTime quotedAt;
}
