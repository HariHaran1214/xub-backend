package com.xub.dto;

import com.xub.model.enums.ProjectStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectDto {
    private Long id;
    private String title;
    private String sector;
    private String description;
    private Long fundRequired;
    private Long fundedAmount;
    private ProjectStatus status;
    private Integer aiScore;
    private String aiSummary;
    private String aiValidationReport;
    private Integer expertScore;
    private String expertNotes;
    private String ideatorName;
    private Long ideatorId;
    private Long teamCount;
    private String riskLevel;
    private String riskExplanation;
    private String roiPotential;
    private String targetMarket;
    private Integer timelineMonths;
    private String location;
    private List<String> requiredSkills;
    private String documentUrls;
    private String revisionNotes;
    private List<MilestoneDto> milestones;
    private List<TeamMemberDto> teamMembers;
    private ZonedDateTime createdAt;
}
