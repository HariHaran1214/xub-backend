package com.xub.dto;

import com.xub.model.enums.TeamMemberStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamMemberDto {
    private Long id;
    private Long projectId;
    private String projectTitle;
    private Long executorId;
    private String executorName;
    private List<String> skills;
    private String roleTitle;
    private Long budget;
    private TeamMemberStatus status;
    private ZonedDateTime joinedAt;
}

