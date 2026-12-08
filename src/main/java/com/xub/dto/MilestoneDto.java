package com.xub.dto;

import com.xub.model.enums.MilestoneStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneDto {
    private Long id;
    private Long projectId;
    private String title;
    private String description;
    private Long fundAmount;
    private MilestoneStatus status;
    private ZonedDateTime dueDate;
    private ZonedDateTime completedAt;
}

