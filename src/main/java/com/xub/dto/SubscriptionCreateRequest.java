package com.xub.dto;

import com.xub.model.enums.SubscriptionPlan;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SubscriptionCreateRequest {
    @NotNull(message = "Plan is required")
    private SubscriptionPlan plan;
}
