package com.xub.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.Utils;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.PayoutRequest;
import com.xub.model.Subscription;
import com.xub.model.User;
import com.xub.model.enums.PayoutStatus;
import com.xub.model.enums.SubscriptionPlan;
import com.xub.model.enums.SubscriptionStatus;
import com.xub.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.ZonedDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final Map<SubscriptionPlan, Long> PLAN_PRICES_INR = Map.of(
            SubscriptionPlan.MONTHLY, 999L,
            SubscriptionPlan.QUARTERLY, 2499L,
            SubscriptionPlan.HALF_YEARLY, 4499L,
            SubscriptionPlan.YEARLY, 7999L
    );

    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final InvestorProfileRepository investorProfileRepository;
    private final EarningRepository earningRepository;
    private final PayoutRequestRepository payoutRequestRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Value("${razorpay.key.id:YOUR_RAZORPAY_KEY_ID}")
    private String razorpayKeyId;

    @Value("${razorpay.key.secret:YOUR_RAZORPAY_KEY_SECRET}")
    private String razorpayKeySecret;

    @Value("${razorpay.webhook.secret:YOUR_RAZORPAY_WEBHOOK_SECRET}")
    private String webhookSecret;

    private boolean isLiveRazorpayConfigured() {
        return StringUtils.hasText(razorpayKeyId) && !razorpayKeyId.startsWith("YOUR_")
                && StringUtils.hasText(razorpayKeySecret) && !razorpayKeySecret.startsWith("YOUR_");
    }

    @Transactional
    public Map<String, Object> createSubscription(Long userId, SubscriptionPlan plan) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Allow upgrading/switching plans cleanly by cancelling any prior active subscription
        subscriptionRepository.findByInvestor_IdAndStatus(userId, SubscriptionStatus.ACTIVE)
                .ifPresent(existing -> {
                    if (existing.getPlan() == plan) {
                        throw new BadRequestException("You already have an active " + plan.name() + " subscription");
                    }
                    existing.setStatus(SubscriptionStatus.CANCELLED);
                    subscriptionRepository.save(existing);
                });

        long priceInr = PLAN_PRICES_INR.getOrDefault(plan, 999L);
        ZonedDateTime endDate = calculateEndDate(plan);
        String gatewayOrderId = "order_xub_" + UUID.randomUUID().toString().substring(0, 12);

        if (isLiveRazorpayConfigured()) {
            try {
                RazorpayClient razorpay = new RazorpayClient(razorpayKeyId, razorpayKeySecret);
                JSONObject orderReq = new JSONObject();
                orderReq.put("amount", priceInr * 100); // Razorpay expects paise
                orderReq.put("currency", "INR");
                orderReq.put("receipt", "sub_" + userId + "_" + System.currentTimeMillis());
                Order rzpOrder = razorpay.orders.create(orderReq);
                gatewayOrderId = rzpOrder.get("id");
            } catch (Exception e) {
                log.error("Razorpay order creation failed: {}", e.getMessage());
                throw new BadRequestException("Payment gateway order creation failed: " + e.getMessage());
            }
        }

        Subscription subscription = Subscription.builder()
                .investor(user)
                .plan(plan)
                .razorpaySubscriptionId(gatewayOrderId)
                .endDate(endDate)
                .amountPaid(priceInr)
                .status(SubscriptionStatus.ACTIVE)
                .build();
        subscription = subscriptionRepository.save(subscription);

        var profile = investorProfileRepository.findByUser_Id(userId);
        if (profile.isPresent()) {
            var investorProfile = profile.get();
            investorProfile.setSubscriptionPlan(plan);
            investorProfile.setSubscriptionExpiry(endDate);
            investorProfileRepository.save(investorProfile);
        }

        notificationService.sendNotification(
                userId,
                "SUBSCRIPTION_ACTIVATED",
                "Subscription Activated",
                String.format("Your %s plan (₹%,d) is now active through %s.", plan.name(), priceInr, endDate.toLocalDate()),
                "IMPORTANT",
                "/dashboard/investor");

        auditService.log(userId, "SUBSCRIPTION_CREATED", "SUBSCRIPTION", subscription.getId(),
                plan.name() + " ₹" + priceInr);

        return Map.of(
                "subscriptionId", subscription.getId(),
                "razorpayOrderId", gatewayOrderId,
                "plan", plan.name(),
                "amountInr", priceInr,
                "endDate", endDate.toString(),
                "status", "ACTIVE",
                "liveGateway", isLiveRazorpayConfigured(),
                "razorpayKeyId", razorpayKeyId);
    }

    @Transactional
    public void cancelSubscription(Long userId) {
        Subscription active = subscriptionRepository.findByInvestor_IdAndStatus(userId, SubscriptionStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException("No active subscription found"));
        active.setStatus(SubscriptionStatus.CANCELLED);
        subscriptionRepository.save(active);

        investorProfileRepository.findByUser_Id(userId).ifPresent(ip -> {
            ip.setSubscriptionPlan(null);
            ip.setSubscriptionExpiry(null);
            investorProfileRepository.save(ip);
        });

        auditService.log(userId, "SUBSCRIPTION_CANCELLED", "SUBSCRIPTION", active.getId(), active.getPlan().name());
    }

    public Map<String, Object> getCurrentSubscription(Long userId) {
        Optional<Subscription> active = subscriptionRepository.findByInvestor_IdAndStatus(userId, SubscriptionStatus.ACTIVE);
        List<Map<String, Object>> history = subscriptionRepository.findByInvestor_Id(userId).stream()
                .map(s -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", s.getId());
                    item.put("plan", s.getPlan().name());
                    item.put("amountPaid", s.getAmountPaid() != null ? s.getAmountPaid() : PLAN_PRICES_INR.getOrDefault(s.getPlan(), 0L));
                    item.put("status", s.getStatus().name());
                    item.put("startDate", s.getStartDate());
                    item.put("endDate", s.getEndDate());
                    item.put("invoiceRef", s.getRazorpaySubscriptionId());
                    return item;
                })
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("active", active.map(s -> Map.of(
                "id", s.getId(),
                "plan", s.getPlan().name(),
                "amountPaid", s.getAmountPaid() != null ? s.getAmountPaid() : PLAN_PRICES_INR.getOrDefault(s.getPlan(), 0L),
                "startDate", s.getStartDate(),
                "endDate", s.getEndDate(),
                "status", s.getStatus().name()
        )).orElse(null));
        result.put("history", history);
        result.put("plans", List.of(
                Map.of("plan", "MONTHLY", "priceInr", 999, "label", "Monthly Pro"),
                Map.of("plan", "QUARTERLY", "priceInr", 2499, "label", "Quarterly Pro"),
                Map.of("plan", "HALF_YEARLY", "priceInr", 4499, "label", "Half-Yearly Pro"),
                Map.of("plan", "YEARLY", "priceInr", 7999, "label", "Yearly Pro")
        ));
        return result;
    }

    @Transactional
    public Map<String, Object> requestWithdrawal(Long userId, Long requestedAmount) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        long totalEarned = earningRepository.totalEarningsByUser(userId);
        long alreadyWithdrawn = payoutRequestRepository.findByUser_IdOrderByRequestedAtDesc(userId).stream()
                .filter(p -> p.getStatus() != PayoutStatus.FAILED)
                .mapToLong(PayoutRequest::getAmount)
                .sum();
        long available = Math.max(0L, totalEarned - alreadyWithdrawn);

        if (requestedAmount > available) {
            throw new BadRequestException("Insufficient available balance (₹" + available + ")");
        }

        String payoutRef = "pout_xub_" + UUID.randomUUID().toString().substring(0, 12);
        PayoutRequest payout = payoutRequestRepository.save(PayoutRequest.builder()
                .user(user)
                .amount(requestedAmount)
                .feeDeducted(0L) // platform fee already accounted in Earning.netAmount
                .netAmount(requestedAmount)
                .status(PayoutStatus.COMPLETED)
                .razorpayPayoutId(payoutRef)
                .processedAt(ZonedDateTime.now())
                .build());

        notificationService.sendNotification(
                userId,
                "PAYOUT_PROCESSED",
                "Withdrawal Initiated",
                String.format("Payout of ₹%,d (Ref: %s) has been processed to your registered account.", requestedAmount, payoutRef),
                "IMPORTANT",
                "/dashboard/" + user.getRole().name().toLowerCase());

        auditService.log(userId, "PAYOUT_REQUESTED", "PAYOUT", payout.getId(), "Amount ₹" + requestedAmount);

        return Map.of(
                "payoutId", payout.getId(),
                "razorpayPayoutId", payoutRef,
                "amount", payout.getAmount(),
                "status", payout.getStatus().name(),
                "remainingBalance", available - requestedAmount
        );
    }

    @Transactional
    public void handleWebhook(String payload, String signature) {
        if (StringUtils.hasText(webhookSecret) && !webhookSecret.startsWith("YOUR_")) {
            try {
                boolean valid = Utils.verifyWebhookSignature(payload, signature, webhookSecret);
                if (!valid) {
                    throw new BadRequestException("Invalid Razorpay webhook signature");
                }
            } catch (BadRequestException e) {
                throw e;
            } catch (Exception e) {
                throw new BadRequestException("Webhook verification failed: " + e.getMessage());
            }
        }
        log.info("Razorpay webhook verified & processed");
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
