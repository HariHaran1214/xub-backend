package com.xub.model;

import com.xub.model.enums.InvestmentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.ZonedDateTime;

@Entity
@Table(name = "investments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Investment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investor_id", nullable = false)
    private User investor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "amount_invested", nullable = false)
    private Long amountInvested;

    @Column(name = "escrow_held", nullable = false)
    private Long escrowHeld;

    @Column(name = "escrow_released", nullable = false)
    private Long escrowReleased;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "investment_status")
    @Builder.Default
    private InvestmentStatus status = InvestmentStatus.ACTIVE;

    @Column(name = "invested_at")
    @Builder.Default
    private ZonedDateTime investedAt = ZonedDateTime.now();
}
