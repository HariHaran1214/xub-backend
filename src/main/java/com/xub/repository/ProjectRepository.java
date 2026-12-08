package com.xub.repository;

import com.xub.model.Project;
import com.xub.model.enums.ProjectStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
    List<Project> findByIdeator_Id(Long ideatorId);

    List<Project> findByStatus(ProjectStatus status);

    List<Project> findByStatusIn(List<ProjectStatus> statuses);

    List<Project> findByExpert_Id(Long expertId);

    @Query("SELECT p FROM Project p WHERE p.status IN ('APPROVED', 'FUNDED') ORDER BY p.aiScore DESC")
    List<Project> findRecommendedProjects();

    @Query("SELECT p FROM Project p WHERE p.status = 'UNDER_REVIEW' AND p.expert IS NULL")
    List<Project> findPendingExpertReview();

    List<Project> findByStatusAndExpert_Id(ProjectStatus status, Long expertId);

    long countByStatusIn(List<ProjectStatus> statuses);

    @Query("SELECT p FROM Project p WHERE p.status IN ('APPROVED', 'FUNDED', 'IN_PROGRESS', 'COMPLETED') ORDER BY p.createdAt DESC")
    List<Project> findMarketplaceProjects();
}
