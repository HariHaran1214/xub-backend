package com.xub.repository;

import com.xub.model.ExecutorProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExecutorProfileRepository extends JpaRepository<ExecutorProfile, Long> {
    Optional<ExecutorProfile> findByUser_Id(Long userId);

    List<ExecutorProfile> findByExperienceLevelIn(List<String> levels);
}
