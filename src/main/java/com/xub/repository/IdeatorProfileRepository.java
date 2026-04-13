package com.xub.repository;

import com.xub.model.IdeatorProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IdeatorProfileRepository extends JpaRepository<IdeatorProfile, Long> {
    Optional<IdeatorProfile> findByUser_Id(Long userId);
}
