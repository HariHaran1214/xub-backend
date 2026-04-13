package com.xub.dto;

import com.xub.model.enums.FundRequestStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FundRequestDto {
    private Long id;
    private Long projectId;
    private String projectName;
    private String milestoneName;
    private Long amountRequested;
    private FundRequestStatus status;
    private ZonedDateTime requestedAt;
    private String ideatorName;
}
