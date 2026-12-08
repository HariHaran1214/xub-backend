package com.xub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvestorDashboardResponse {
    private Long portfolioValue;
    private Long totalInvested;
    private Long capitalInEscrow;
    private Long capitalReleased;
    private Double projectedRoi;
    private String subscriptionPlan;
    private String subscriptionExpiry;
    private Long activeInvestments;
    private Long pendingApprovals;
    private Double monthlyChangePercent;
    private List<ProjectDto> recommendedProjects;
    private List<FundRequestDto> pendingFundRequests;
}
