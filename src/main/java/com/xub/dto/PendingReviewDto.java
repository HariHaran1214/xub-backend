package com.xub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingReviewDto {
    private Long projectId;
    private String projectTitle;
    private String sector;
    private String description;
    private String targetMarket;
    private Integer timelineMonths;
    private Long fundRequired;
    private Integer aiScore;
    private String aiSummary;
    private String aiValidationReport;
    private String ideatorName;
    private Long slaHoursRemaining;
    private ZonedDateTime submittedAt;
}
