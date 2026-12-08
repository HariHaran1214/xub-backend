package com.xub.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

@Data
public class FundReleaseCreateRequest {
    @NotNull(message = "Project ID is required")
    private Long projectId;

    private Long milestoneId;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be positive")
    private Long amount;

    private String completionNotes;
    private String demoUrl;
    private List<String> evidenceUrls;
}

