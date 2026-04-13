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
public class ExecutorMatchDto {
    private Long executorId;
    private String name;
    private List<String> skills;
    private String experienceLevel;
    private Integer matchScore;
    private String reasoning;
}
