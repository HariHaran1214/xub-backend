package com.xub.repository;

import com.xub.model.Investment;
import com.xub.model.enums.InvestmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InvestmentRepository extends JpaRepository<Investment, Long> {
    List<Investment> findByInvestor_Id(Long investorId);

    List<Investment> findByProject_Id(Long projectId);

    List<Investment> findByInvestor_IdAndStatus(Long investorId, InvestmentStatus status);

    @Query("SELECT COALESCE(SUM(i.amountInvested), 0) FROM Investment i WHERE i.investor.id = :investorId")
    Long totalInvestmentByInvestor(Long investorId);

    @Query("SELECT COUNT(i) FROM Investment i WHERE i.investor.id = :investorId AND i.status = 'ACTIVE'")
    Long countActiveInvestments(Long investorId);
}
