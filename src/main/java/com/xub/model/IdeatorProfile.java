package com.xub.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.ZonedDateTime;

@Entity
@Table(name = "ideator_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IdeatorProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    private String bio;

    @Column(name = "sector_expertise")
    private String sectorExpertise;

    @Column(name = "idea_stage", length = 50)
    private String ideaStage;

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;
}
