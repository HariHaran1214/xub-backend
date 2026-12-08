package com.xub.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReviewSubmitRequest {
    @NotNull(message = "Project ID is required")
    private Long projectId;

    @NotNull(message = "Overall score is required")
    @Min(0)
    @Max(100)
    private Integer overallScore;

    private String strengths;
    private String weaknesses;
    private String marketFit;
    private String recommendation;

    private Integer marketFitScore;
    private Integer technicalFeasibilityScore;
    private Integer teamReadinessScore;
    private Integer financialRealismScore;
    private String verdict; // APPROVE, REQUEST_REVISION, REJECT

    @NotNull(message = "Approval decision is required")
    private Boolean approved;
}
