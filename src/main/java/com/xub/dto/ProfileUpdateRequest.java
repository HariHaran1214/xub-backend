package com.xub.dto;

import lombok.Data;
import java.util.List;

@Data
public class ProfileUpdateRequest {
    private String name;
    private String phone;
    private String linkedinUrl;
    private String bankAccountLast4;
    private String bankIfsc;
    private String upiId;
    private Boolean totpEnabled;

    // Role-specific fields
    private String bio;
    private String sectorExpertise;
    private String ideaStage;
    private String specialization;
    private String credentials;
    private String experienceLevel;
    private String domainPreference;
    private String portfolioUrl;
    private List<String> skills;
    private String investmentRange;
    private List<String> sectorsOfInterest;
}

