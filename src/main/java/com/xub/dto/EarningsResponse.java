package com.xub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EarningsResponse {
    private Long totalEarnings;
    private Long totalFees;
    private Long thisMonthEarnings;
    private Long availableBalance;
    private Long pendingEarnings;
    private Integer completedProjects;
    private Double rating;
    private List<String> badges;
    private List<EarningItemDto> recentEarnings;
    private List<Map<String, Object>> payoutHistory;
}
