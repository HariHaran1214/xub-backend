package com.xub.dto;

import com.xub.model.enums.EarningType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EarningItemDto {
    private Long id;
    private Long amount;
    private Long feeDeducted;
    private Long netAmount;
    private EarningType type;
    private String projectName;
    private ZonedDateTime createdAt;
}
