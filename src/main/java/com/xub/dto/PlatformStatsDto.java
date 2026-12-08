package com.xub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformStatsDto {
    private long projectsFunded;
    private long investorsActive;
    private long executorsHired;
    private long ideasValidated;
    private long totalCapitalDeployed;
}

