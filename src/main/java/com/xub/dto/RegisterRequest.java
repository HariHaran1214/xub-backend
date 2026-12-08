package com.xub.dto;

import com.xub.model.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank(message = "Name is required")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters")
    private String password;

    @NotNull(message = "Role is required")
    private UserRole role;

    // Optional profile & onboarding fields
    private String phone;
    private String bio;
    private String sectorExpertise;
    private String ideaStage;
    private String specialization;
    private String experienceLevel;
    private String portfolioUrl;
    private String investmentRange;
    private String[] sectorsOfInterest;
    private String[] skills;
}
