package com.beercompetition.pojo.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 删除酒款的结果，用于前端提示拆单后整单剩余应付金额。
 */
@Data
@Builder
public class AdminEntryDeleteResultVO {

    private Integer deletedCount;

    private Integer canceledMemberCount;

    private Boolean orderCanceled;

    private BigDecimal remainingPayableAmount;
}
