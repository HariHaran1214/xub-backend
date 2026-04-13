package com.xub.dto;

import com.xub.model.enums.ProjectStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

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
    private ProjectStatus status;
    private Integer aiScore;
    private String aiSummary;
    private Integer expertScore;
    private String expertNotes;
    private String ideatorName;
    private Long ideatorId;
    private Long teamCount;
    private String riskLevel;
    private String roiPotential;
    private ZonedDateTime createdAt;
}
