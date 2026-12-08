package com.xub.model;

import com.xub.model.enums.ProjectStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.ZonedDateTime;
import java.util.List;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ideator_id", nullable = false)
    private User ideator;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(nullable = false, length = 100)
    private String sector;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "fund_required", nullable = false)
    private Long fundRequired;

    @Enumerated(EnumType.STRING)
    @Column
    @Builder.Default
    private ProjectStatus status = ProjectStatus.DRAFT;

    @Column(name = "ai_score")
    private Integer aiScore;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "expert_id")
    private User expert;

    @Column(name = "expert_score")
    private Integer expertScore;

    @Column(name = "expert_notes", columnDefinition = "TEXT")
    private String expertNotes;

    @Column(name = "target_market", columnDefinition = "TEXT")
    private String targetMarket;

    @Column(name = "timeline_months")
    @Builder.Default
    private Integer timelineMonths = 6;

    @Column(name = "required_skills", columnDefinition = "TEXT[]")
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> requiredSkills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "document_urls", columnDefinition = "jsonb")
    @Builder.Default
    private String documentUrls = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_validation_report", columnDefinition = "jsonb")
    private String aiValidationReport;

    @Column(name = "risk_level", length = 30)
    private String riskLevel;

    @Column(name = "risk_explanation", columnDefinition = "TEXT")
    private String riskExplanation;

    @Column(name = "revision_notes", columnDefinition = "TEXT")
    private String revisionNotes;

    @Column(length = 100)
    @Builder.Default
    private String location = "India";

    @Column(name = "expert_assigned_at")
    private ZonedDateTime expertAssignedAt;

    @Column(name = "reviewed_at")
    private ZonedDateTime reviewedAt;

    @Column(name = "funded_amount")
    @Builder.Default
    private Long fundedAmount = 0L;

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private ZonedDateTime updatedAt;
}
