package com.xub.service;

import com.xub.dto.AuthResponse;
import com.xub.dto.LoginRequest;
import com.xub.dto.RegisterRequest;
import com.xub.exception.BadRequestException;
import com.xub.model.*;
import com.xub.model.enums.UserRole;
import com.xub.repository.*;
import com.xub.security.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

        private final UserRepository userRepository;
        private final InvestorProfileRepository investorProfileRepository;
        private final IdeatorProfileRepository ideatorProfileRepository;
        private final ExecutorProfileRepository executorProfileRepository;
        private final ExpertProfileRepository expertProfileRepository;
        private final PasswordEncoder passwordEncoder;
        private final AuthenticationManager authenticationManager;
        private final JwtTokenProvider tokenProvider;

        @Transactional
        public AuthResponse register(RegisterRequest request, HttpServletResponse response) {
                if (userRepository.existsByEmail(request.getEmail())) {
                        throw new BadRequestException("Email already registered");
                }

                User user = User.builder()
                                .name(request.getName())
                                .email(request.getEmail())
                                .passwordHash(passwordEncoder.encode(request.getPassword()))
                                .role(request.getRole())
                                .build();
                user = userRepository.save(user);

                // Create role-specific profile
                createRoleProfile(user, request);

                // Generate tokens and set cookies
                setAuthCookies(user.getEmail(), response);

                return AuthResponse.builder()
                                .userId(user.getId())
                                .name(user.getName())
                                .email(user.getEmail())
                                .role(user.getRole())
                                .message("Registration successful")
                                .build();
        }

        public AuthResponse login(LoginRequest request, HttpServletResponse response) {
                Authentication authentication = authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

                User user = userRepository.findByEmail(request.getEmail())
                                .orElseThrow(() -> new BadRequestException("User not found"));

                setAuthCookies(user.getEmail(), response);

                return AuthResponse.builder()
                                .userId(user.getId())
                                .name(user.getName())
                                .email(user.getEmail())
                                .role(user.getRole())
                                .message("Login successful")
                                .build();
        }

        public AuthResponse refresh(String refreshToken, HttpServletResponse response) {
                if (!tokenProvider.validateToken(refreshToken)) {
                        throw new BadRequestException("Invalid refresh token");
                }
                String email = tokenProvider.getEmailFromToken(refreshToken);
                User user = userRepository.findByEmail(email)
                                .orElseThrow(() -> new BadRequestException("User not found"));

                setAuthCookies(email, response);

                return AuthResponse.builder()
                                .userId(user.getId())
                                .name(user.getName())
                                .email(user.getEmail())
                                .role(user.getRole())
                                .message("Token refreshed")
                                .build();
        }

        public void logout(HttpServletResponse response) {
                Cookie accessCookie = new Cookie("xub_access_token", "");
                accessCookie.setHttpOnly(true);
                accessCookie.setSecure(false);
                accessCookie.setPath("/");
                accessCookie.setMaxAge(0);

                Cookie refreshCookie = new Cookie("xub_refresh_token", "");
                refreshCookie.setHttpOnly(true);
                refreshCookie.setSecure(false);
                refreshCookie.setPath("/");
                refreshCookie.setMaxAge(0);

                response.addCookie(accessCookie);
                response.addCookie(refreshCookie);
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
                                        InvestorProfile.builder().user(user).build());
                        case IDEATOR -> ideatorProfileRepository.save(
                                        IdeatorProfile.builder()
                                                        .user(user)
                                                        .bio(request.getBio())
                                                        .sectorExpertise(request.getSectorExpertise())
                                                        .build());
                        case EXECUTOR -> executorProfileRepository.save(
                                        ExecutorProfile.builder()
                                                        .user(user)
                                                        .skills(request.getSkills() != null
                                                                        ? Arrays.asList(request.getSkills())
                                                                        : List.of())
                                                        .experienceLevel(request.getExperienceLevel())
                                                        .build());
                        case EXPERT -> expertProfileRepository.save(
                                        ExpertProfile.builder()
                                                        .user(user)
                                                        .specialization(request.getSpecialization())
                                                        .build());
                }
        }
}
