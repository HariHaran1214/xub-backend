package com.xub.service;

import com.xub.dto.AuthResponse;
import com.xub.dto.ChangePasswordRequest;
import com.xub.dto.KycSubmitRequest;
import com.xub.dto.RegisterRequest;
import com.xub.exception.BadRequestException;
import com.xub.model.InvestorProfile;
import com.xub.model.User;
import com.xub.model.enums.UserRole;
import com.xub.repository.*;
import com.xub.security.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private InvestorProfileRepository investorProfileRepository;
    @Mock private IdeatorProfileRepository ideatorProfileRepository;
    @Mock private ExecutorProfileRepository executorProfileRepository;
    @Mock private ExpertProfileRepository expertProfileRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private OtpAndEmailService otpAndEmailService;
    @Mock private AuditService auditService;
    @Mock private AIService aiService;

    @InjectMocks
    private AuthService authService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = User.builder()
                .id(10L)
                .name("Test Investor")
                .email("test@xub.com")
                .passwordHash("hashed")
                .role(UserRole.INVESTOR)
                .build();
    }

    @Test
    void registerCreatesRoleProfileAndSetsCookies() {
        RegisterRequest req = new RegisterRequest();
        req.setName("Test Investor");
        req.setEmail("Test@Xub.com");
        req.setPassword("Password123!");
        req.setRole(UserRole.INVESTOR);
        req.setPhone("+919876543210");

        when(userRepository.existsByEmail("Test@Xub.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123!")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(investorProfileRepository.save(any(InvestorProfile.class))).thenAnswer(i -> i.getArgument(0));
        when(tokenProvider.generateAccessToken("test@xub.com")).thenReturn("access-jwt");
        when(tokenProvider.generateRefreshToken("test@xub.com")).thenReturn("refresh-jwt");
        when(tokenProvider.getAccessTokenExpiryMs()).thenReturn(900000L);
        when(tokenProvider.getRefreshTokenExpiryMs()).thenReturn(604800000L);
        when(subscriptionRepository.findByInvestor_IdAndStatus(any(), any())).thenReturn(Optional.empty());
        when(investorProfileRepository.findByUser_Id(10L)).thenReturn(Optional.empty());

        MockHttpServletResponse response = new MockHttpServletResponse();
        AuthResponse res = authService.register(req, response);

        assertThat(res.getUserId()).isEqualTo(10L);
        assertThat(res.getRole()).isEqualTo(UserRole.INVESTOR);
        Cookie refreshCookie = response.getCookie("xub_refresh_token");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.getPath()).isEqualTo("/api/auth/refresh");
        verify(otpAndEmailService).generateEmailVerificationToken(10L, "test@xub.com");
    }

    @Test
    void logoutClearsRefreshCookieOnApiAuthRefreshPath() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        authService.logout(response);

        Cookie[] cookies = response.getCookies();
        assertThat(cookies).isNotNull();
        assertThat(cookies)
                .anySatisfy(c -> {
                    assertThat(c.getName()).isEqualTo("xub_refresh_token");
                    assertThat(c.getPath()).isEqualTo("/api/auth/refresh");
                    assertThat(c.getMaxAge()).isZero();
                });
        assertThat(cookies)
                .anySatisfy(c -> {
                    assertThat(c.getName()).isEqualTo("xub_access_token");
                    assertThat(c.getPath()).isEqualTo("/");
                    assertThat(c.getMaxAge()).isZero();
                });
    }

    @Test
    void submitKycValidatesPanFormat() {
        when(userRepository.findByEmail("test@xub.com")).thenReturn(Optional.of(sampleUser));
        KycSubmitRequest badReq = new KycSubmitRequest();
        badReq.setDocumentType("PAN");
        badReq.setDocumentNumber("INVALID123");

        assertThatThrownBy(() -> authService.submitKyc("test@xub.com", badReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid PAN format");

        KycSubmitRequest goodReq = new KycSubmitRequest();
        goodReq.setDocumentType("PAN");
        goodReq.setDocumentNumber("ABCDE1234F");
        goodReq.setBankAccountLast4("4321");
        goodReq.setBankIfsc("HDFC0001234");

        var result = authService.submitKyc("test@xub.com", goodReq);
        assertThat(result.get("kycStatus")).isEqualTo("VERIFIED");
        assertThat(sampleUser.getKycStatus()).isEqualTo("VERIFIED");
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        when(userRepository.findByEmail("test@xub.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setCurrentPassword("wrong");
        req.setNewPassword("NewPassword123!");

        assertThatThrownBy(() -> authService.changePassword("test@xub.com", req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Current password is incorrect");
    }
}

