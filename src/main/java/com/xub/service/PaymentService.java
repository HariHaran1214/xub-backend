package com.xub.service;

import com.xub.exception.BadRequestException;
import com.xub.model.Subscription;
import com.xub.model.User;
import com.xub.model.enums.SubscriptionPlan;
import com.xub.model.enums.SubscriptionStatus;
import com.xub.repository.InvestorProfileRepository;
import com.xub.repository.SubscriptionRepository;
import com.xub.repository.UserRepository;
import com.xub.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final InvestorProfileRepository investorProfileRepository;

    @Value("${razorpay.key.id}")
    private String razorpayKeyId;

    @Value("${razorpay.key.secret}")
    private String razorpayKeySecret;

    @Transactional
    public Map<String, Object> createSubscription(Long userId, SubscriptionPlan plan) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Check for existing active subscription
        subscriptionRepository.findByInvestor_IdAndStatus(userId, SubscriptionStatus.ACTIVE)
                .ifPresent(sub -> {
                    throw new BadRequestException("You already have an active subscription");
                });

        // Calculate end date based on plan
        ZonedDateTime endDate = calculateEndDate(plan);

        Subscription subscription = Subscription.builder()
                .investor(user)
                .plan(plan)
                .endDate(endDate)
                .status(SubscriptionStatus.ACTIVE)
                .build();
        subscription = subscriptionRepository.save(subscription);

        // Update investor profile
        var profile = investorProfileRepository.findByUser_Id(userId);
        if (profile.isPresent()) {
            var investorProfile = profile.get();
            investorProfile.setSubscriptionPlan(plan);
            investorProfile.setSubscriptionExpiry(endDate);
            investorProfileRepository.save(investorProfile);
        }

        // In production, create Razorpay subscription via their API
        // RazorpayClient razorpay = new RazorpayClient(razorpayKeyId,
        // razorpayKeySecret);
        // JSONObject subscriptionRequest = new JSONObject();
        // com.razorpay.Subscription rzpSub =
        // razorpay.subscriptions.create(subscriptionRequest);

        return Map.of(
                "subscriptionId", subscription.getId(),
                "plan", plan.name(),
                "endDate", endDate.toString(),
                "status", "ACTIVE",
                "razorpayKeyId", razorpayKeyId);
    }

    public void handleWebhook(String payload, String signature) {
        // Verify Razorpay webhook signature
        // In production: Utils.verifyWebhookSignature(payload, signature,
        // webhookSecret);
        log.info("Razorpay webhook received: {}", payload);
    }

    private ZonedDateTime calculateEndDate(SubscriptionPlan plan) {
        ZonedDateTime now = ZonedDateTime.now();
        return switch (plan) {
            case MONTHLY -> now.plusMonths(1);
            case QUARTERLY -> now.plusMonths(3);
            case HALF_YEARLY -> now.plusMonths(6);
            case YEARLY -> now.plusYears(1);
        };
    }
}
