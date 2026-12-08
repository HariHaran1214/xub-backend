package com.xub.repository;

import com.xub.model.Milestone;
import com.xub.model.enums.MilestoneStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MilestoneRepository extends JpaRepository<Milestone, Long> {
    List<Milestone> findByProject_Id(Long projectId);

    List<Milestone> findByProject_IdOrderByIdAsc(Long projectId);

    List<Milestone> findByProject_IdAndStatus(Long projectId, MilestoneStatus status);
}
