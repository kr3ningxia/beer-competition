package com.beercompetition.pojo.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class AdminEntryDetailVO {

    private Long id;
    private String uuid;
    private String labelCode;
    private String shortCode;
    private String scanToken;
    private Long competitionId;
    private String competitionName;
    private String competitionCode;
    private String name;
    private String breweryCompanyName;
    private String breweryContactName;
    private Long categoryId;
    private String categoryName;
    private String style;
    private String boxNumber;
    private BigDecimal abv;
    private String status;
    private String paymentStatus;
    private EntryPaymentVO payment;
    private BankTransferVO bankTransfer;
    private EntryRefundVO refund;
    private String offlineRefundAccountName;
    private String offlineRefundBankName;
    private String offlineRefundAccountNoLast4;
    private String offlineRefundTransferNo;
    private LocalDateTime offlineRefundTime;
    private Long offlineRefundVoucherAssetId;
    private String refundStatus;
    private String refundReason;
    private String refundContactWechat;
    private LocalDateTime refundRequestedAt;
    private LocalDateTime refundProcessedAt;
    private String deliveryStatus;
    private EntryDeliveryVO delivery;
    private Boolean stored;
    private Boolean assigned;
    private Boolean resultPublished;
    private Boolean canConfirmPayment;
    private Boolean canMarkStored;
    private Boolean canUnmarkStored;
    private Boolean canCancel;
    private Boolean canCancelOrder;
    private Boolean canApproveRefund;
    private Boolean canRejectRefund;
    private Boolean canRetryRefund;
    private Boolean canConfirmOfflineRefund;
    private Boolean canEdit;
    private LocalDateTime submittedAt;
    private List<EntryExtraFieldVO> extraFields;
    private List<AdminEntryTraceVO> traces;
    private List<AdminEntryLogVO> logs;
}
