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
public class EarningsResponse {
    private Long totalEarnings;
    private Long totalFees;
    private Long thisMonthEarnings;
    private Integer completedProjects;
    private Double rating;
    private List<EarningItemDto> recentEarnings;
}
