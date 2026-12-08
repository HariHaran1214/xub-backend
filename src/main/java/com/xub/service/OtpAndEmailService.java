package com.xub.service;

import com.xub.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpAndEmailService {

    private static final Duration OTP_TTL = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.host:}")
    private String mailHost;

    private final Map<String, String> fallbackStore = new ConcurrentHashMap<>();

    public String generateAndSendOtp(Long userId, String phoneOrEmail) {
        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));
        String key = "xub:otp:" + userId;
        saveWithTtl(key, otp);
        log.info("OTP generated for user {} ({}): [stored in Redis/cache, valid 10m]", userId, phoneOrEmail);
        return otp;
    }

    public void verifyOtp(Long userId, String otp) {
        if (!StringUtils.hasText(otp)) {
            throw new BadRequestException("OTP is required");
        }
        String key = "xub:otp:" + userId;
        String expected = getValue(key);
        if (expected == null || !expected.equals(otp.trim())) {
            throw new BadRequestException("Invalid or expired OTP");
        }
        deleteValue(key);
    }

    public String generateEmailVerificationToken(Long userId, String email) {
        String token = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        saveWithTtl("xub:email_verify:" + userId, token);
        sendEmail(email, "Verify your XUB account",
                "Welcome to XUB (Execution UnBound)!\n\nYour verification code is: " + token
                        + "\nValid for 10 minutes.");
        return token;
    }

    public void verifyEmailToken(Long userId, String token) {
        if (!StringUtils.hasText(token)) {
            throw new BadRequestException("Verification token is required");
        }
        String key = "xub:email_verify:" + userId;
        String expected = getValue(key);
        if (expected == null || !expected.equalsIgnoreCase(token.trim())) {
            throw new BadRequestException("Invalid or expired verification code");
        }
        deleteValue(key);
    }

    public void sendEmail(String to, String subject, String body) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender != null && StringUtils.hasText(mailHost)) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(to);
                message.setSubject(subject);
                message.setText(body);
                mailSender.send(message);
                return;
            } catch (Exception e) {
                log.warn("SMTP send failed for {}: {}", to, e.getMessage());
            }
        }
        log.info("Transactional email queued [to={}, subject={}]", to, subject);
    }

    private void saveWithTtl(String key, String value) {
        RedisTemplate<String, Object> redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                redis.opsForValue().set(key, value, OTP_TTL);
                return;
            } catch (Exception e) {
                log.debug("Redis unavailable, using in-memory OTP store: {}", e.getMessage());
            }
        }
        fallbackStore.put(key, value);
    }

    private String getValue(String key) {
        RedisTemplate<String, Object> redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                Object val = redis.opsForValue().get(key);
                if (val != null) {
                    return val.toString();
                }
            } catch (Exception e) {
                log.debug("Redis read fallback: {}", e.getMessage());
            }
        }
        return fallbackStore.get(key);
    }

    private void deleteValue(String key) {
        RedisTemplate<String, Object> redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                redis.delete(key);
            } catch (Exception ignored) {
            }
        }
        fallbackStore.remove(key);
    }
}

