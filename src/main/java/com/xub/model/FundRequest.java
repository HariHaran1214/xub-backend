package com.xub.model;

import com.xub.model.enums.FundRequestStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
    @Column(length = 50)
    @Builder.Default
    private FundRequestStatus status = FundRequestStatus.PENDING;

    @Column(name = "completion_notes", columnDefinition = "TEXT")
    private String completionNotes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_urls", columnDefinition = "jsonb")
    @Builder.Default
    private String evidenceUrls = "[]";

    @Column(name = "demo_url", length = 500)
    private String demoUrl;

    @Column(name = "ai_confidence_score")
    private Integer aiConfidenceScore;

    @Column(name = "ai_verification_notes", columnDefinition = "TEXT")
    private String aiVerificationNotes;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "requested_at")
    @Builder.Default
    private ZonedDateTime requestedAt = ZonedDateTime.now();

    @Column(name = "reviewed_at")
    private ZonedDateTime reviewedAt;
}
