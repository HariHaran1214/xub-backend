package com.xub.dto;

import com.xub.model.enums.TaskStatus;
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
public class TaskDto {
    private Long id;
    private Long projectId;
    private String projectName;
    private String milestoneTitle;
    private String title;
    private String description;
    private Integer estimatedHours;
    private List<String> requiredSkills;
    private String steps;
    private TaskStatus status;
    private String aiGuidance;
    private ZonedDateTime createdAt;
}
