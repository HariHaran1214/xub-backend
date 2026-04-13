package com.xub.repository;

import com.xub.model.Earning;
import com.xub.model.enums.EarningType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EarningRepository extends JpaRepository<Earning, Long> {
    List<Earning> findByUser_Id(Long userId);

    List<Earning> findByUser_IdAndType(Long userId, EarningType type);

    @Query("SELECT COALESCE(SUM(e.netAmount), 0) FROM Earning e WHERE e.user.id = :userId")
    Long totalEarningsByUser(Long userId);

    @Query("SELECT COALESCE(SUM(e.feeDeducted), 0) FROM Earning e WHERE e.user.id = :userId")
    Long totalFeesDeducted(Long userId);
}
