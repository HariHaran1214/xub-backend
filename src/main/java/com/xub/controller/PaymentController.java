package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.dto.SubscriptionCreateRequest;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.PaymentService;
import com.xub.exception.ResourceNotFoundException;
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
        User user = userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Map<String, Object> result = paymentService.createSubscription(user.getId(), request.getPlan());
        return ResponseEntity.ok(ApiResponse.success("Subscription created", result));
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(
            @RequestBody String payload,
            @RequestHeader("X-Razorpay-Signature") String signature) {
        paymentService.handleWebhook(payload, signature);
        return ResponseEntity.ok("OK");
    }
}
