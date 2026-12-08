package com.xub.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;

@Entity
@Table(name = "executor_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExecutorProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(columnDefinition = "TEXT[]")
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> skills;

    @Column(name = "experience_level")
    private String experienceLevel;

    @Column(name = "portfolio_url")
    private String portfolioUrl;

    @Column(precision = 3, scale = 2)
    @Builder.Default
    private BigDecimal rating = BigDecimal.ZERO;

    @Column(name = "completed_projects")
    @Builder.Default
    private Integer completedProjects = 0;

    @Column(columnDefinition = "TEXT")
    private String bio;

    @Column(name = "domain_preference")
    private String domainPreference;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skill_gaps", columnDefinition = "jsonb")
    @Builder.Default
    private String skillGaps = "[]";

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;
}
