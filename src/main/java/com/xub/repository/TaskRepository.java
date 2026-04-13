package com.xub.repository;

import com.xub.model.Task;
import com.xub.model.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByProject_Id(Long projectId);

    List<Task> findByExecutor_Id(Long executorId);

    List<Task> findByExecutor_IdAndStatus(Long executorId, TaskStatus status);

    List<Task> findByMilestone_Id(Long milestoneId);
}
