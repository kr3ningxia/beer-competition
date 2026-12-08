package com.beercompetition.pojo.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CategoryAdvanceTarget(@NotNull Long categoryId, @NotNull @Min(0) Integer targetCount) {
}
