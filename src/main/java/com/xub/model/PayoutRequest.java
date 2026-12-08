package com.xub.model;

import com.xub.model.enums.PayoutStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.ZonedDateTime;

@Entity
@Table(name = "payout_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayoutRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Long amount;

    @Column(name = "fee_deducted")
    @Builder.Default
    private Long feeDeducted = 0L;

    @Column(name = "net_amount", nullable = false)
    private Long netAmount;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    @Builder.Default
    private PayoutStatus status = PayoutStatus.PROCESSING;

    @Column(name = "razorpay_payout_id")
    private String razorpayPayoutId;

    @Column(name = "requested_at")
    @Builder.Default
    private ZonedDateTime requestedAt = ZonedDateTime.now();

    @Column(name = "processed_at")
    private ZonedDateTime processedAt;
}

