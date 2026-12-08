package com.beercompetition.pojo.po;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("round_table_advance_target")
public class RoundTableAdvanceTarget {
    private Long roundTableId;
    private Long categoryId;
    private Integer targetCount;
}
