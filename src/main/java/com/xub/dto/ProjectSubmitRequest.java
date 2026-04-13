package com.xub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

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
}
