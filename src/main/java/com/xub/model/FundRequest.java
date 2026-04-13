package com.xub.model;

import com.xub.model.enums.FundRequestStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.ZonedDateTime;

@Entity
@Table(name = "fund_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FundRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ideator_id", nullable = false)
    private User ideator;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "milestone_id")
    private Milestone milestone;

    @Column(name = "amount_requested", nullable = false)
    private Long amountRequested;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "fund_request_status")
    @Builder.Default
    private FundRequestStatus status = FundRequestStatus.PENDING;

    @Column(name = "requested_at")
    @Builder.Default
    private ZonedDateTime requestedAt = ZonedDateTime.now();

    @Column(name = "reviewed_at")
    private ZonedDateTime reviewedAt;
}
