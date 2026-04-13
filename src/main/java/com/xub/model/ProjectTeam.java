package com.xub.model;

import com.xub.model.enums.TeamMemberStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.ZonedDateTime;

@Entity
@Table(name = "project_team")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectTeam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "executor_id", nullable = false)
    private User executor;

    @Column(name = "role_title", nullable = false)
    private String roleTitle;

    @Builder.Default
    private Long budget = 0L;

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "team_member_status")
    @Builder.Default
    private TeamMemberStatus status = TeamMemberStatus.INVITED;

    @Column(name = "joined_at")
    @Builder.Default
    private ZonedDateTime joinedAt = ZonedDateTime.now();
}
