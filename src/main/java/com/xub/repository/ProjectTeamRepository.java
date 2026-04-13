package com.xub.repository;

import com.xub.model.ProjectTeam;
import com.xub.model.enums.TeamMemberStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectTeamRepository extends JpaRepository<ProjectTeam, Long> {
    List<ProjectTeam> findByProject_Id(Long projectId);

    List<ProjectTeam> findByExecutor_Id(Long executorId);

    List<ProjectTeam> findByExecutor_IdAndStatus(Long executorId, TeamMemberStatus status);

    long countByProject_IdAndStatus(Long projectId, TeamMemberStatus status);
}
