package com.xub.service;

import com.xub.dto.*;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.*;
import com.xub.model.enums.SubscriptionStatus;
import com.xub.model.enums.UserRole;
import com.xub.repository.*;
import com.xub.security.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final InvestorProfileRepository investorProfileRepository;
    private final IdeatorProfileRepository ideatorProfileRepository;
    private final ExecutorProfileRepository executorProfileRepository;
    private final ExpertProfileRepository expertProfileRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final OtpAndEmailService otpAndEmailService;
    private final AuditService auditService;
    private final AIService aiService;

    @Transactional
    public AuthResponse register(RegisterRequest request, HttpServletResponse response) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email already registered");
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail().toLowerCase().trim())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .phone(request.getPhone())
                .emailVerified(false)
                .phoneVerified(false)
                .kycStatus("PENDING")
                .build();
        user = userRepository.save(user);

        createRoleProfile(user, request);
        setAuthCookies(user.getEmail(), response);

        otpAndEmailService.generateEmailVerificationToken(user.getId(), user.getEmail());
        auditService.log(user.getId(), "USER_REGISTERED", "USER", user.getId(), "Role: " + user.getRole());

        return buildAuthResponse(user, "Registration successful");
    }

    public AuthResponse login(LoginRequest request, HttpServletResponse response) {
        String email = request.getEmail().toLowerCase().trim();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.getPassword()));

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("User not found"));

        setAuthCookies(user.getEmail(), response);
        auditService.log(user.getId(), "USER_LOGIN", "USER", user.getId(), "Login succeeded");

        return buildAuthResponse(user, "Login successful");
    }

    public AuthResponse refresh(String refreshToken, HttpServletResponse response) {
        if (!tokenProvider.validateToken(refreshToken)) {
            throw new BadRequestException("Invalid refresh token");
        }
        String email = tokenProvider.getEmailFromToken(refreshToken);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("User not found"));

        setAuthCookies(email, response);
        return buildAuthResponse(user, "Token refreshed");
    }

    public void logout(HttpServletResponse response) {
        Cookie accessCookie = new Cookie("xub_access_token", "");
        accessCookie.setHttpOnly(true);
        accessCookie.setSecure(false);
        accessCookie.setPath("/");
        accessCookie.setMaxAge(0);

        // Must match setAuthCookies path ("/api/auth/refresh") to actually delete the cookie!
        Cookie refreshCookieApi = new Cookie("xub_refresh_token", "");
        refreshCookieApi.setHttpOnly(true);
        refreshCookieApi.setSecure(false);
        refreshCookieApi.setPath("/api/auth/refresh");
        refreshCookieApi.setMaxAge(0);

        Cookie refreshCookieRoot = new Cookie("xub_refresh_token", "");
        refreshCookieRoot.setHttpOnly(true);
        refreshCookieRoot.setSecure(false);
        refreshCookieRoot.setPath("/");
        refreshCookieRoot.setMaxAge(0);

        response.addCookie(accessCookie);
        response.addCookie(refreshCookieApi);
        response.addCookie(refreshCookieRoot);
    }

    public Map<String, Object> getCurrentUserProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("userId", user.getId());
        profile.put("name", user.getName());
        profile.put("email", user.getEmail());
        profile.put("role", user.getRole());
        profile.put("phone", user.getPhone());
        profile.put("emailVerified", Boolean.TRUE.equals(user.getEmailVerified()));
        profile.put("phoneVerified", Boolean.TRUE.equals(user.getPhoneVerified()));
        profile.put("kycStatus", user.getKycStatus() != null ? user.getKycStatus() : "PENDING");
        profile.put("totpEnabled", Boolean.TRUE.equals(user.getTotpEnabled()));
        profile.put("bankAccountLast4", user.getBankAccountLast4());
        profile.put("bankIfsc", user.getBankIfsc());
        profile.put("upiId", user.getUpiId());
        profile.put("linkedinUrl", user.getLinkedinUrl());

        switch (user.getRole()) {
            case INVESTOR -> investorProfileRepository.findByUser_Id(user.getId()).ifPresent(ip -> {
                profile.put("subscriptionPlan", ip.getSubscriptionPlan() != null ? ip.getSubscriptionPlan().name() : null);
                profile.put("subscriptionExpiry", ip.getSubscriptionExpiry());
                profile.put("investmentRange", ip.getInvestmentRange());
                profile.put("sectorsOfInterest", ip.getSectorsOfInterest() != null ? ip.getSectorsOfInterest() : List.of());
                profile.put("portfolioValue", ip.getPortfolioValue());
                profile.put("totalInvested", ip.getTotalInvested());
            });
            case IDEATOR -> ideatorProfileRepository.findByUser_Id(user.getId()).ifPresent(idp -> {
                profile.put("bio", idp.getBio());
                profile.put("sectorExpertise", idp.getSectorExpertise());
                profile.put("ideaStage", idp.getIdeaStage());
            });
            case EXECUTOR -> executorProfileRepository.findByUser_Id(user.getId()).ifPresent(ep -> {
                profile.put("skills", ep.getSkills() != null ? ep.getSkills() : List.of());
                profile.put("experienceLevel", ep.getExperienceLevel());
                profile.put("portfolioUrl", ep.getPortfolioUrl());
                profile.put("bio", ep.getBio());
                profile.put("domainPreference", ep.getDomainPreference());
                profile.put("rating", ep.getRating());
                profile.put("completedProjects", ep.getCompletedProjects());
            });
            case EXPERT -> expertProfileRepository.findByUser_Id(user.getId()).ifPresent(exp -> {
                profile.put("specialization", exp.getSpecialization());
                profile.put("credentials", exp.getCredentials());
                profile.put("badges", exp.getBadges() != null ? exp.getBadges() : List.of());
                profile.put("rating", exp.getRating());
                profile.put("totalReviews", exp.getTotalReviews());
                profile.put("avgTurnaroundHours", exp.getAvgTurnaroundHours());
            });
        }
        return profile;
    }

    @Transactional
    public Map<String, Object> updateProfile(String email, ProfileUpdateRequest req) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (StringUtils.hasText(req.getName())) user.setName(req.getName().trim());
        if (req.getPhone() != null) user.setPhone(req.getPhone().trim());
        if (req.getLinkedinUrl() != null) user.setLinkedinUrl(req.getLinkedinUrl().trim());
        if (req.getBankAccountLast4() != null) user.setBankAccountLast4(req.getBankAccountLast4().trim());
        if (req.getBankIfsc() != null) user.setBankIfsc(req.getBankIfsc().trim().toUpperCase());
        if (req.getUpiId() != null) user.setUpiId(req.getUpiId().trim());
        if (req.getTotpEnabled() != null) user.setTotpEnabled(req.getTotpEnabled());
        userRepository.save(user);

        switch (user.getRole()) {
            case INVESTOR -> investorProfileRepository.findByUser_Id(user.getId()).ifPresent(ip -> {
                if (req.getInvestmentRange() != null) ip.setInvestmentRange(req.getInvestmentRange());
                if (req.getSectorsOfInterest() != null) ip.setSectorsOfInterest(req.getSectorsOfInterest());
                investorProfileRepository.save(ip);
            });
            case IDEATOR -> ideatorProfileRepository.findByUser_Id(user.getId()).ifPresent(idp -> {
                if (req.getBio() != null) idp.setBio(req.getBio());
                if (req.getSectorExpertise() != null) idp.setSectorExpertise(req.getSectorExpertise());
                if (req.getIdeaStage() != null) idp.setIdeaStage(req.getIdeaStage());
                ideatorProfileRepository.save(idp);
            });
            case EXECUTOR -> executorProfileRepository.findByUser_Id(user.getId()).ifPresent(ep -> {
                if (req.getBio() != null) ep.setBio(req.getBio());
                if (req.getExperienceLevel() != null) ep.setExperienceLevel(req.getExperienceLevel());
                if (req.getDomainPreference() != null) ep.setDomainPreference(req.getDomainPreference());
                if (req.getPortfolioUrl() != null) ep.setPortfolioUrl(req.getPortfolioUrl());
                if (req.getSkills() != null) {
                    ep.setSkills(req.getSkills());
                }
                executorProfileRepository.save(ep);
            });
            case EXPERT -> expertProfileRepository.findByUser_Id(user.getId()).ifPresent(exp -> {
                if (req.getSpecialization() != null) exp.setSpecialization(req.getSpecialization());
                if (req.getCredentials() != null) exp.setCredentials(req.getCredentials());
                expertProfileRepository.save(exp);
            });
        }

        auditService.log(user.getId(), "PROFILE_UPDATED", "USER", user.getId(), "Profile updated");
        return getCurrentUserProfile(email);
    }

    @Transactional
    public Map<String, Object> submitKyc(String email, KycSubmitRequest req) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String docNum = req.getDocumentNumber().trim().toUpperCase();
        if ("PAN".equalsIgnoreCase(req.getDocumentType()) && !docNum.matches("[A-Z]{5}[0-9]{4}[A-Z]")) {
            throw new BadRequestException("Invalid PAN format (expected format like ABCDE1234F)");
        }
        if ("AADHAAR".equalsIgnoreCase(req.getDocumentType()) && !docNum.matches("\\d{12}")) {
            throw new BadRequestException("Invalid Aadhaar format (expected 12 digits)");
        }

        if (StringUtils.hasText(req.getBankAccountLast4())) {
            user.setBankAccountLast4(req.getBankAccountLast4());
        }
        if (StringUtils.hasText(req.getBankIfsc())) {
            user.setBankIfsc(req.getBankIfsc().toUpperCase());
        }
        user.setKycStatus("VERIFIED");
        user.setKycReference(req.getDocumentType().toUpperCase() + "-VERIFIED-" + UUID.randomUUID().toString().substring(0, 8));
        userRepository.save(user);

        auditService.log(user.getId(), "KYC_VERIFIED", "USER", user.getId(),
                "Document type: " + req.getDocumentType());

        return Map.of(
                "kycStatus", user.getKycStatus(),
                "kycReference", user.getKycReference(),
                "message", "Identity verification completed");
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest req) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        userRepository.save(user);
        auditService.log(user.getId(), "PASSWORD_CHANGED", "USER", user.getId(), "Password rotated");
    }

    public Map<String, Object> sendPhoneOtp(String email, String phone) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (StringUtils.hasText(phone)) {
            user.setPhone(phone.trim());
            userRepository.save(user);
        }
        String target = StringUtils.hasText(user.getPhone()) ? user.getPhone() : user.getEmail();
        otpAndEmailService.generateAndSendOtp(user.getId(), target);
        return Map.of("sentTo", target, "expiresInSeconds", 600);
    }

    @Transactional
    public void verifyPhoneOtp(String email, String otp) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        otpAndEmailService.verifyOtp(user.getId(), otp);
        user.setPhoneVerified(true);
        userRepository.save(user);
        auditService.log(user.getId(), "PHONE_VERIFIED", "USER", user.getId(), "OTP verified");
    }

    @Transactional
    public void verifyEmail(String email, String code) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        otpAndEmailService.verifyEmailToken(user.getId(), code);
        user.setEmailVerified(true);
        userRepository.save(user);
        auditService.log(user.getId(), "EMAIL_VERIFIED", "USER", user.getId(), "Email verified");
    }

    public Map<String, Object> exportUserData(String email) {
        Map<String, Object> data = getCurrentUserProfile(email);
        data.put("exportedAt", java.time.ZonedDateTime.now().toString());
        data.put("compliance", "DPDP Act Data Portability Export");
        return data;
    }

    private AuthResponse buildAuthResponse(User user, String message) {
        String subPlan = null;
        if (user.getRole() == UserRole.INVESTOR) {
            subPlan = subscriptionRepository.findByInvestor_IdAndStatus(user.getId(), SubscriptionStatus.ACTIVE)
                    .map(s -> s.getPlan().name())
                    .orElseGet(() -> investorProfileRepository.findByUser_Id(user.getId())
                            .map(ip -> ip.getSubscriptionPlan() != null ? ip.getSubscriptionPlan().name() : null)
                            .orElse(null));
        }

        return AuthResponse.builder()
                .userId(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .phone(user.getPhone())
                .emailVerified(Boolean.TRUE.equals(user.getEmailVerified()))
                .phoneVerified(Boolean.TRUE.equals(user.getPhoneVerified()))
                .kycStatus(user.getKycStatus() != null ? user.getKycStatus() : "PENDING")
                .totpEnabled(Boolean.TRUE.equals(user.getTotpEnabled()))
                .subscriptionPlan(subPlan)
                .message(message)
                .build();
    }

    private void setAuthCookies(String email, HttpServletResponse response) {
        String accessToken = tokenProvider.generateAccessToken(email);
        String refreshToken = tokenProvider.generateRefreshToken(email);

        Cookie accessCookie = new Cookie("xub_access_token", accessToken);
        accessCookie.setHttpOnly(true);
        accessCookie.setSecure(false);
        accessCookie.setPath("/");
        accessCookie.setMaxAge((int) (tokenProvider.getAccessTokenExpiryMs() / 1000));

        Cookie refreshCookie = new Cookie("xub_refresh_token", refreshToken);
        refreshCookie.setHttpOnly(true);
        refreshCookie.setSecure(false);
        refreshCookie.setPath("/api/auth/refresh");
        refreshCookie.setMaxAge((int) (tokenProvider.getRefreshTokenExpiryMs() / 1000));

        response.addCookie(accessCookie);
        response.addCookie(refreshCookie);
    }

    private void createRoleProfile(User user, RegisterRequest request) {
        switch (user.getRole()) {
            case INVESTOR -> investorProfileRepository.save(
                    InvestorProfile.builder()
                            .user(user)
                            .investmentRange(request.getInvestmentRange())
                            .sectorsOfInterest(request.getSectorsOfInterest() != null
                                    ? Arrays.asList(request.getSectorsOfInterest())
                                    : List.of())
                            .build());
            case IDEATOR -> ideatorProfileRepository.save(
                    IdeatorProfile.builder()
                            .user(user)
                            .bio(request.getBio())
                            .sectorExpertise(request.getSectorExpertise())
                            .ideaStage(request.getIdeaStage())
                            .build());
            case EXECUTOR -> executorProfileRepository.save(
                    ExecutorProfile.builder()
                            .user(user)
                            .skills(request.getSkills() != null
                                    ? Arrays.asList(request.getSkills())
                                    : List.of())
                            .experienceLevel(request.getExperienceLevel())
                            .portfolioUrl(request.getPortfolioUrl())
                            .bio(request.getBio())
                            .domainPreference(request.getSectorExpertise())
                            .build());
            case EXPERT -> expertProfileRepository.save(
                    ExpertProfile.builder()
                            .user(user)
                            .specialization(request.getSpecialization())
                            .credentials(request.getBio())
                            .build());
        }
    }
}
