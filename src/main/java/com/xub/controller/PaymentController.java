package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.dto.SubscriptionCreateRequest;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final UserRepository userRepository;

    @PostMapping("/subscription/create")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSubscription(
            Authentication auth,
            @Valid @RequestBody SubscriptionCreateRequest request) {
        User user = getUser(auth);
        Map<String, Object> result = paymentService.createSubscription(user.getId(), request.getPlan());
        return ResponseEntity.ok(ApiResponse.success("Subscription created", result));
    }

    @GetMapping("/subscription/current")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCurrentSubscription(Authentication auth) {
        User user = getUser(auth);
        return ResponseEntity.ok(ApiResponse.success(paymentService.getCurrentSubscription(user.getId())));
    }

    @PostMapping("/subscription/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelSubscription(Authentication auth) {
        User user = getUser(auth);
        paymentService.cancelSubscription(user.getId());
        return ResponseEntity.ok(ApiResponse.success("Subscription cancelled", null));
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        paymentService.handleWebhook(payload, signature);
        return ResponseEntity.ok("OK");
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
