package com.beercompetition.pojo.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class AdminEntryDeleteImpactVO {

    private Long entryId;
    private String entryName;
    private String shortCode;
    private String status;
    private String paymentStatus;
    private String payMethod;
    private String deliveryStatus;
    private Integer roundAssignmentCount;
    private Integer scoreSessionCount;
    private Integer scoreRecordCount;
    private Integer roundResultCount;
    private Integer awardResultCount;
    private Boolean resultPublished;
    private Boolean highRisk;
    private Boolean refundConfirmationRequired;
    private Long paymentOrderId;
    private String paymentOrderNo;
    private String paymentOrderStatus;
    private BigDecimal paymentOrderAmount;
    private Integer orderMemberCount;
    private Boolean orderAdjustRequired;
    private BigDecimal remainingPayableAmount;
    private String blockerCode;
    private String blockerMessage;
}
