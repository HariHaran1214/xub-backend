package com.xub.model;

import com.xub.model.enums.SubscriptionPlan;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.ZonedDateTime;
import java.util.List;

@Entity
@Table(name = "investor_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InvestorProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "subscription_plan", length = 50)
    private SubscriptionPlan subscriptionPlan;

    @Column(name = "subscription_expiry")
    private ZonedDateTime subscriptionExpiry;

    @Column(name = "portfolio_value")
    @Builder.Default
    private Long portfolioValue = 0L;

    @Column(name = "total_invested")
    @Builder.Default
    private Long totalInvested = 0L;

    @Column(name = "investment_range", length = 100)
    private String investmentRange;

    @Column(name = "sectors_of_interest", columnDefinition = "TEXT[]")
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> sectorsOfInterest;

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;
}
