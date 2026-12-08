package com.xub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

@Data
public class ProjectSubmitRequest {
    @NotBlank(message = "Project title is required")
    private String title;

    @NotBlank(message = "Sector is required")
    private String sector;

    @NotBlank(message = "Description is required")
    private String description;

    @NotNull(message = "Fund required is required")
    @Positive(message = "Fund required must be positive")
    private Long fundRequired;

    private String targetMarket;
    private Integer timelineMonths;
    private String location;
    private List<String> requiredSkills;
    private List<String> documentUrls;
    private List<MilestoneCreateDto> milestones;

    @Data
    public static class MilestoneCreateDto {
        private String title;
        private String description;
        private Long fundAmount;
        private Integer dueDaysFromNow;
    }
}
