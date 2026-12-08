package com.xub.dto;

import com.xub.model.enums.FundRequestStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FundRequestDto {
    private Long id;
    private Long projectId;
    private String projectName;
    private Long milestoneId;
    private String milestoneName;
    private Long amountRequested;
    private FundRequestStatus status;
    private String completionNotes;
    private String evidenceUrls;
    private String demoUrl;
    private Integer aiConfidenceScore;
    private String aiVerificationNotes;
    private String rejectionReason;
    private ZonedDateTime requestedAt;
    private ZonedDateTime reviewedAt;
    private String ideatorName;
}
