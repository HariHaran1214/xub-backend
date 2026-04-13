package com.xub.model;

import com.xub.model.enums.ProjectStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.ZonedDateTime;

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
    @Column(columnDefinition = "project_status")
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

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private ZonedDateTime updatedAt;
}
