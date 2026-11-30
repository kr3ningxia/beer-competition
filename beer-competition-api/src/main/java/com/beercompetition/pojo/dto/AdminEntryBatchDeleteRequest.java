package com.beercompetition.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量清理已取消酒款。仅用于已取消且不涉及未结退款、评审数据的酒款。
 */
@Data
public class AdminEntryBatchDeleteRequest {

    @NotEmpty(message = "请选择要删除的酒款")
    @Size(max = 100, message = "一次最多删除 100 款酒")
    private List<Long> entryIds;

    @NotBlank(message = "请填写删除原因")
    @Size(max = 500, message = "删除原因不能超过 500 个字符")
    private String reason;
}
