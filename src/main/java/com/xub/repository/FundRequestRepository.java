package com.xub.repository;

import com.xub.model.FundRequest;
import com.xub.model.enums.FundRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FundRequestRepository extends JpaRepository<FundRequest, Long> {
    List<FundRequest> findByProject_Id(Long projectId);

    List<FundRequest> findByIdeator_Id(Long ideatorId);

    List<FundRequest> findByStatus(FundRequestStatus status);

    List<FundRequest> findByProject_IdAndStatus(Long projectId, FundRequestStatus status);
}
