package com.beercompetition.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import lombok.Data;

import java.util.List;

@Data
public class RoundTableAllocationRequest {

    private Long id;

    @NotBlank(message = "轮次桌名称不能为空")
    private String name;

    private String captainPublicId;

    private Long categoryId;
    private String categoryMode;

    @NotNull(message = "目标数量不能为空")
    private Integer targetCount;
    @Valid
    private List<CategoryAdvanceTarget> categoryAdvanceTargets;

    private String targetMode;

    private Integer sortOrder;

    private List<String> participantPublicIds;

    @Valid
    private List<RoundTableMemberAllocationRequest> members;

    private List<String> entryUuids;
}
