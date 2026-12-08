package com.xub.controller;

import com.xub.dto.*;
import com.xub.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response) {
        AuthResponse authResponse = authService.register(request, response);
        return ResponseEntity.ok(ApiResponse.success("Registration successful", authResponse));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response) {
        AuthResponse authResponse = authService.login(request, response);
        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = null;
        if (request.getCookies() != null) {
            refreshToken = Arrays.stream(request.getCookies())
                    .filter(c -> "xub_refresh_token".equals(c.getName()))
                    .map(Cookie::getValue)
                    .findFirst()
                    .orElse(null);
        }
        if (refreshToken == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("No refresh token"));
        }
        AuthResponse authResponse = authService.refresh(refreshToken, response);
        return ResponseEntity.ok(ApiResponse.success("Token refreshed", authResponse));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletResponse response) {
        authService.logout(response);
        return ResponseEntity.ok(ApiResponse.success("Logged out", null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<Map<String, Object>>> me(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success(authService.getCurrentUserProfile(auth.getName())));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateProfile(
            Authentication auth,
            @RequestBody ProfileUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Profile updated",
                authService.updateProfile(auth.getName(), request)));
    }

    @PostMapping("/kyc")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitKyc(
            Authentication auth,
            @Valid @RequestBody KycSubmitRequest request) {
        return ResponseEntity.ok(ApiResponse.success("KYC verified",
                authService.submitKyc(auth.getName(), request)));
    }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            Authentication auth,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(auth.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Password updated", null));
    }

    @PostMapping("/otp/send")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendOtp(
            Authentication auth,
            @RequestParam(required = false) String phone) {
        return ResponseEntity.ok(ApiResponse.success("OTP sent", authService.sendPhoneOtp(auth.getName(), phone)));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<ApiResponse<Void>> verifyOtp(
            Authentication auth,
            @RequestParam String otp) {
        authService.verifyPhoneOtp(auth.getName(), otp);
        return ResponseEntity.ok(ApiResponse.success("Phone verified", null));
    }

    @PostMapping("/email/verify")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            Authentication auth,
            @RequestParam String code) {
        authService.verifyEmail(auth.getName(), code);
        return ResponseEntity.ok(ApiResponse.success("Email verified", null));
    }

    @GetMapping("/export-data")
    public ResponseEntity<ApiResponse<Map<String, Object>>> exportData(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success(authService.exportUserData(auth.getName())));
    }
}
