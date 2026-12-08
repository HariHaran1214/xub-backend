package com.xub.controller;

import com.xub.dto.*;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.Project;
import com.xub.model.ProjectTeam;
import com.xub.model.User;
import com.xub.model.enums.TeamMemberStatus;
import com.xub.model.enums.UserRole;
import com.xub.repository.ProjectRepository;
import com.xub.repository.ProjectTeamRepository;
import com.xub.repository.UserRepository;
import com.xub.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ideator")
@PreAuthorize("hasRole('IDEATOR')")
@RequiredArgsConstructor
public class IdeatorController {

    private final ProjectService projectService;
    private final FundService fundService;
    private final MatchingService matchingService;
    private final AIService aiService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamRepository projectTeamRepository;

    @PostMapping("/project/submit")
    public ResponseEntity<ApiResponse<ProjectDto>> submitProject(
            Authentication auth,
            @Valid @RequestBody ProjectSubmitRequest request) {
        User user = getUser(auth);
        ProjectDto project = projectService.submitProject(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Project submitted for review", project));
    }

    @PostMapping("/project/prescore")
    public ResponseEntity<ApiResponse<Map<String, Object>>> prescorePitch(
            @RequestBody Map<String, String> payload) {
        return ResponseEntity.ok(ApiResponse.success(aiService.scorePitchRealtime(
                payload.getOrDefault("title", ""),
                payload.getOrDefault("sector", ""),
                payload.getOrDefault("description", ""))));
    }

    @GetMapping("/project/active")
    public ResponseEntity<ApiResponse<List<ProjectDto>>> getActiveProjects(Authentication auth) {
        User user = getUser(auth);
        return ResponseEntity.ok(ApiResponse.success(projectService.getProjectsByIdeator(user.getId())));
    }

    @PostMapping("/fund/request")
    public ResponseEntity<ApiResponse<FundRequestDto>> requestFund(
            Authentication auth,
            @RequestParam Long projectId,
            @RequestParam(required = false) Long milestoneId,
            @RequestParam Long amount) {
        User user = getUser(auth);
        FundRequestDto fundRequest = fundService.createFundRequest(
                user.getId(), projectId, milestoneId, amount);
        return ResponseEntity.ok(ApiResponse.success("Fund request submitted", fundRequest));
    }

    @PostMapping("/fund/request/v2")
    public ResponseEntity<ApiResponse<FundRequestDto>> requestFundWithEvidence(
            Authentication auth,
            @Valid @RequestBody FundReleaseCreateRequest request) {
        User user = getUser(auth);
        FundRequestDto fundRequest = fundService.createFundRequest(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Fund request submitted with AI verification", fundRequest));
    }

    @GetMapping("/fund/requests")
    public ResponseEntity<ApiResponse<List<FundRequestDto>>> getMyFundRequests(Authentication auth) {
        User user = getUser(auth);
        return ResponseEntity.ok(ApiResponse.success(fundService.getFundRequestsForIdeator(user.getId())));
    }

    @GetMapping("/team/suggestions")
    public ResponseEntity<ApiResponse<List<ExecutorMatchDto>>> getTeamSuggestions(
            Authentication auth,
            @RequestParam Long projectId) {
        User user = getUser(auth);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getIdeator().getId().equals(user.getId())) {
            throw new UnauthorizedException("Only the project ideator can view team suggestions");
        }
        return ResponseEntity.ok(ApiResponse.success(matchingService.getExecutorSuggestions(projectId)));
    }

    @PostMapping("/team/invite")
    public ResponseEntity<ApiResponse<TeamMemberDto>> inviteExecutor(
            Authentication auth,
            @RequestParam Long projectId,
            @RequestParam Long executorId,
            @RequestParam(defaultValue = "Full Stack Developer") String roleTitle,
            @RequestParam(defaultValue = "25000") Long budget) {
        User ideator = getUser(auth);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getIdeator().getId().equals(ideator.getId())) {
            throw new UnauthorizedException("Only the project ideator can invite team members");
        }
        User executor = userRepository.findById(executorId)
                .orElseThrow(() -> new ResourceNotFoundException("Executor not found"));
        if (executor.getRole() != UserRole.EXECUTOR) {
            throw new BadRequestException("Invited user is not an EXECUTOR");
        }

        var existing = projectTeamRepository.findByProject_IdAndExecutor_Id(projectId, executorId);
        if (existing.isPresent()) {
            throw new BadRequestException("Executor already invited or active on this project");
        }

        ProjectTeam team = projectTeamRepository.save(ProjectTeam.builder()
                .project(project)
                .executor(executor)
                .roleTitle(roleTitle)
                .budget(budget)
                .status(TeamMemberStatus.INVITED)
                .build());

        notificationService.sendNotification(
                executor.getId(),
                "TEAM_INVITE",
                "Project Invitation Received",
                String.format("%s invited you to join '%s' as %s (Budget: ₹%,d).",
                        ideator.getName(), project.getTitle(), roleTitle, budget),
                "IMPORTANT",
                "/dashboard/executor");

        auditService.log(ideator.getId(), "TEAM_INVITED", "PROJECT_TEAM", team.getId(),
                "Invited executor " + executorId + " to project " + projectId);

        TeamMemberDto dto = TeamMemberDto.builder()
                .id(team.getId())
                .projectId(project.getId())
                .projectTitle(project.getTitle())
                .executorId(executor.getId())
                .executorName(executor.getName())
                .roleTitle(team.getRoleTitle())
                .budget(team.getBudget())
                .status(team.getStatus())
                .joinedAt(team.getJoinedAt())
                .build();
        return ResponseEntity.ok(ApiResponse.success("Executor invited", dto));
    }

    @GetMapping("/team/members")
    public ResponseEntity<ApiResponse<List<TeamMemberDto>>> getTeamMembers(
            Authentication auth,
            @RequestParam Long projectId) {
        User ideator = getUser(auth);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getIdeator().getId().equals(ideator.getId())) {
            throw new UnauthorizedException("Access denied");
        }
        List<TeamMemberDto> members = projectTeamRepository.findByProject_Id(projectId).stream()
                .map(t -> TeamMemberDto.builder()
                        .id(t.getId())
                        .projectId(projectId)
                        .projectTitle(project.getTitle())
                        .executorId(t.getExecutor().getId())
                        .executorName(t.getExecutor().getName())
                        .roleTitle(t.getRoleTitle())
                        .budget(t.getBudget())
                        .status(t.getStatus())
                        .joinedAt(t.getJoinedAt())
                        .build())
                .toList();
        return ResponseEntity.ok(ApiResponse.success(members));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
