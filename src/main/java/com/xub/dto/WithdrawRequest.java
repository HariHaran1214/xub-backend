package com.xub.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class WithdrawRequest {
    @NotNull(message = "Amount is required")
    @Positive(message = "Withdrawal amount must be positive")
    private Long amount;
}

