package com.xub.dto;

import com.xub.model.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private Long userId;
    private String name;
    private String email;
    private UserRole role;
    private String phone;
    private Boolean emailVerified;
    private Boolean phoneVerified;
    private String kycStatus;
    private Boolean totpEnabled;
    private String subscriptionPlan;
    private String message;
}
