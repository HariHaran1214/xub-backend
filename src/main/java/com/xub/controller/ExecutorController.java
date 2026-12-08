package com.xub.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.*;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.*;
import com.xub.model.enums.*;
import com.xub.repository.*;
import com.xub.service.AIService;
import com.xub.service.NotificationService;
import com.xub.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/executor")
@PreAuthorize("hasRole('EXECUTOR')")
@RequiredArgsConstructor
public class ExecutorController {

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final ProjectTeamRepository projectTeamRepository;
    private final EarningRepository earningRepository;
    private final ExecutorProfileRepository executorProfileRepository;
    private final PayoutRequestRepository payoutRequestRepository;
    private final ProjectRepository projectRepository;
    private final MilestoneRepository milestoneRepository;
    private final AIService aiService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @GetMapping("/projects/matched")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMatchedProjects(Authentication auth) {
        User user = getUser(auth);
        List<ProjectTeam> teams = projectTeamRepository.findByExecutor_IdAndStatus(
                user.getId(), TeamMemberStatus.ACTIVE);

        List<Map<String, Object>> projects = teams.stream()
                .map(t -> {
                    Project p = t.getProject();
                    List<Task> projectTasks = taskRepository.findByProject_Id(p.getId()).stream()
                            .filter(task -> task.getExecutor() != null && task.getExecutor().getId().equals(user.getId()))
                            .toList();
                    long completedCount = projectTasks.stream().filter(task -> task.getStatus() == TaskStatus.COMPLETED).count();
                    int progress = projectTasks.isEmpty() ? 40 : (int) Math.round((completedCount * 100.0) / projectTasks.size());

                    var nextMilestone = milestoneRepository.findByProject_IdOrderByIdAsc(p.getId()).stream()
                            .filter(m -> m.getStatus() == MilestoneStatus.IN_PROGRESS || m.getStatus() == MilestoneStatus.PENDING)
                            .findFirst();

                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("projectId", p.getId());
                    m.put("projectTitle", p.getTitle());
                    m.put("sector", p.getSector());
                    m.put("roleTitle", t.getRoleTitle());
                    m.put("budget", t.getBudget());
                    m.put("status", t.getStatus().name());
                    m.put("progress", progress);
                    m.put("nextMilestone", nextMilestone.map(Milestone::getTitle).orElse("Final Delivery"));
                    m.put("nextMilestoneAmount", nextMilestone.map(Milestone::getFundAmount).orElse(t.getBudget()));
                    return m;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(projects));
    }

    @GetMapping("/opportunities")
    public ResponseEntity<ApiResponse<List<ProjectDto>>> getOpenOpportunities(Authentication auth) {
        User user = getUser(auth);
        ExecutorProfile profile = executorProfileRepository.findByUser_Id(user.getId()).orElse(null);
        List<String> mySkills = profile != null && profile.getSkills() != null ? profile.getSkills() : List.of();
        Set<Long> myProjectIds = projectTeamRepository.findByExecutor_Id(user.getId()).stream()
                .map(pt -> pt.getProject().getId())
                .collect(Collectors.toSet());

        List<ProjectDto> open = projectRepository.findByStatusIn(List.of(ProjectStatus.APPROVED, ProjectStatus.FUNDED, ProjectStatus.IN_PROGRESS)).stream()
                .filter(p -> !myProjectIds.contains(p.getId()))
                .map(p -> ProjectDto.builder()
                        .id(p.getId())
                        .title(p.getTitle())
                        .sector(p.getSector())
                        .description(p.getDescription())
                        .fundRequired(p.getFundRequired())
                        .status(p.getStatus())
                        .aiScore(p.getAiScore())
                        .ideatorName(p.getIdeator().getName())
                        .ideatorId(p.getIdeator().getId())
                        .requiredSkills(p.getRequiredSkills())
                        .teamCount(projectTeamRepository.countByProject_IdAndStatus(p.getId(), TeamMemberStatus.ACTIVE))
                        .riskLevel(mySkills.isEmpty() ? "Match" : "Matched")
                        .createdAt(p.getCreatedAt())
                        .build())
                .toList();
        return ResponseEntity.ok(ApiResponse.success(open));
    }

    @GetMapping("/invites")
    public ResponseEntity<ApiResponse<List<TeamMemberDto>>> getInvites(Authentication auth) {
        User user = getUser(auth);
        List<TeamMemberDto> invites = projectTeamRepository.findByExecutor_IdAndStatus(user.getId(), TeamMemberStatus.INVITED)
                .stream()
                .map(t -> TeamMemberDto.builder()
                        .id(t.getId())
                        .projectId(t.getProject().getId())
                        .projectTitle(t.getProject().getTitle())
                        .executorId(user.getId())
                        .executorName(user.getName())
                        .roleTitle(t.getRoleTitle())
                        .budget(t.getBudget())
                        .status(t.getStatus())
                        .joinedAt(t.getJoinedAt())
                        .build())
                .toList();
        return ResponseEntity.ok(ApiResponse.success(invites));
    }

    @PostMapping("/invite/{teamId}/respond")
    @Transactional
    public ResponseEntity<ApiResponse<String>> respondToInvite(
            Authentication auth,
            @PathVariable Long teamId,
            @RequestParam boolean accept) {
        User user = getUser(auth);
        ProjectTeam team = projectTeamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        if (!team.getExecutor().getId().equals(user.getId())) {
            throw new UnauthorizedException("This invitation belongs to another executor");
        }
        if (team.getStatus() != TeamMemberStatus.INVITED) {
            throw new BadRequestException("Invitation already processed");
        }

        if (accept) {
            team.setStatus(TeamMemberStatus.ACTIVE);
            projectTeamRepository.save(team);

            Project project = team.getProject();
            if (project.getStatus() == ProjectStatus.FUNDED || project.getStatus() == ProjectStatus.APPROVED) {
                project.setStatus(ProjectStatus.IN_PROGRESS);
                projectRepository.save(project);
            }

            Milestone activeMilestone = milestoneRepository.findByProject_IdOrderByIdAsc(project.getId()).stream()
                    .findFirst().orElse(null);
            aiService.modularizeTasksForProject(project, user, activeMilestone);

            notificationService.sendNotification(
                    project.getIdeator().getId(),
                    "TEAM_JOINED",
                    "Executor Joined Your Team",
                    String.format("%s accepted your invitation for '%s'. AI task board has been generated!",
                            user.getName(), project.getTitle()),
                    "IMPORTANT",
                    "/dashboard/ideator/team");
            return ResponseEntity.ok(ApiResponse.success("Invitation accepted & AI tasks generated", "ACTIVE"));
        } else {
            team.setStatus(TeamMemberStatus.REMOVED);
            projectTeamRepository.save(team);
            return ResponseEntity.ok(ApiResponse.success("Invitation declined", "REMOVED"));
        }
    }

    @GetMapping("/tasks/current")
    public ResponseEntity<ApiResponse<List<TaskDto>>> getCurrentTasks(Authentication auth) {
        User user = getUser(auth);
        List<TaskDto> tasks = taskRepository.findByExecutor_IdAndStatus(user.getId(), TaskStatus.IN_PROGRESS)
                .stream()
                .map(this::toTaskDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(tasks));
    }

    @GetMapping("/tasks/all")
    public ResponseEntity<ApiResponse<List<TaskDto>>> getAllTasks(Authentication auth) {
        User user = getUser(auth);
        List<TaskDto> tasks = taskRepository.findByExecutor_Id(user.getId())
                .stream()
                .map(this::toTaskDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(tasks));
    }

    @PostMapping("/task/step/complete")
    @Transactional
    public ResponseEntity<ApiResponse<TaskDto>> completeTaskStep(
            Authentication auth,
            @RequestParam Long taskId,
            @RequestParam Integer stepIndex,
            @RequestParam(required = false, defaultValue = "true") Boolean completed) {
        User user = getUser(auth);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        if (task.getExecutor() == null || !task.getExecutor().getId().equals(user.getId())) {
            throw new UnauthorizedException("You can only update steps on your assigned tasks");
        }

        try {
            List<Map<String, Object>> stepsList = objectMapper.readValue(
                    task.getSteps() != null ? task.getSteps() : "[]",
                    new TypeReference<>() {});
            if (stepIndex < 0 || stepIndex >= stepsList.size()) {
                throw new BadRequestException("Invalid step index: " + stepIndex);
            }
            stepsList.get(stepIndex).put("completed", completed);
            task.setSteps(objectMapper.writeValueAsString(stepsList));

            long doneCount = stepsList.stream()
                    .filter(s -> Boolean.TRUE.equals(s.get("completed")))
                    .count();
            if (!stepsList.isEmpty() && doneCount == stepsList.size()) {
                task.setStatus(TaskStatus.COMPLETED);
                var risk = aiService.computeProjectRisk(task.getProject());
                task.getProject().setRiskLevel(risk.riskLevel());
                task.getProject().setRiskExplanation(risk.explanation());
                projectRepository.save(task.getProject());
            } else if (doneCount > 0) {
                task.setStatus(TaskStatus.IN_PROGRESS);
            } else {
                task.setStatus(TaskStatus.TODO);
            }
            task = taskRepository.save(task);
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Unable to update task steps: " + e.getMessage());
        }

        return ResponseEntity.ok(ApiResponse.success("Step updated", toTaskDto(task)));
    }

    @GetMapping("/earnings")
    public ResponseEntity<ApiResponse<EarningsResponse>> getEarnings(Authentication auth) {
        User user = getUser(auth);
        ExecutorProfile profile = executorProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        Long totalEarnings = earningRepository.totalEarningsByUser(user.getId());
        Long totalFees = earningRepository.totalFeesDeducted(user.getId());
        List<EarningItemDto> recentEarnings = earningRepository.findByUser_Id(user.getId())
                .stream()
                .map(e -> EarningItemDto.builder()
                        .id(e.getId())
                        .amount(e.getAmount())
                        .feeDeducted(e.getFeeDeducted())
                        .netAmount(e.getNetAmount())
                        .type(e.getType())
                        .projectName(e.getProject() != null ? e.getProject().getTitle() : null)
                        .createdAt(e.getCreatedAt())
                        .build())
                .collect(Collectors.toList());

        List<PayoutRequest> payouts = payoutRequestRepository.findByUser_IdOrderByRequestedAtDesc(user.getId());
        long withdrawn = payouts.stream()
                .filter(p -> p.getStatus() != PayoutStatus.FAILED)
                .mapToLong(PayoutRequest::getAmount)
                .sum();
        long availableBalance = Math.max(0L, totalEarnings - withdrawn);

        long pendingEarnings = projectTeamRepository.findByExecutor_IdAndStatus(user.getId(), TeamMemberStatus.ACTIVE)
                .stream()
                .mapToLong(t -> t.getBudget() != null ? t.getBudget() : 0L)
                .sum();

        List<Map<String, Object>> payoutHistory = payouts.stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "amount", p.getAmount(),
                        "status", p.getStatus().name(),
                        "reference", p.getRazorpayPayoutId() != null ? p.getRazorpayPayoutId() : "",
                        "requestedAt", p.getRequestedAt().toString()))
                .toList();

        EarningsResponse response = EarningsResponse.builder()
                .totalEarnings(totalEarnings)
                .totalFees(totalFees)
                .thisMonthEarnings(totalEarnings)
                .availableBalance(availableBalance)
                .pendingEarnings(pendingEarnings)
                .completedProjects(profile.getCompletedProjects())
                .rating(profile.getRating() != null ? profile.getRating().doubleValue() : 0.0)
                .recentEarnings(recentEarnings)
                .payoutHistory(payoutHistory)
                .build();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/withdraw")
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdraw(
            Authentication auth,
            @Valid @RequestBody WithdrawRequest request) {
        User user = getUser(auth);
        return ResponseEntity.ok(ApiResponse.success("Withdrawal processed",
                paymentService.requestWithdrawal(user.getId(), request.getAmount())));
    }

    @PutMapping("/profile")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSkillProfile(
            Authentication auth,
            @RequestBody ProfileUpdateRequest request) {
        User user = getUser(auth);
        ExecutorProfile profile = executorProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Executor profile not found"));

        if (request.getSkills() != null) profile.setSkills(request.getSkills());
        if (request.getExperienceLevel() != null) profile.setExperienceLevel(request.getExperienceLevel());
        if (request.getPortfolioUrl() != null) profile.setPortfolioUrl(request.getPortfolioUrl());
        if (request.getBio() != null) profile.setBio(request.getBio());
        if (request.getDomainPreference() != null) profile.setDomainPreference(request.getDomainPreference());

        var gaps = aiService.analyzeSkillGaps(profile.getSkills(), profile.getDomainPreference());
        try {
            profile.setSkillGaps(objectMapper.writeValueAsString(gaps));
        } catch (Exception ignored) {
        }
        executorProfileRepository.save(profile);

        return ResponseEntity.ok(ApiResponse.success("Skill profile updated", Map.of(
                "skills", profile.getSkills() != null ? profile.getSkills() : List.of(),
                "experienceLevel", profile.getExperienceLevel() != null ? profile.getExperienceLevel() : "",
                "portfolioUrl", profile.getPortfolioUrl() != null ? profile.getPortfolioUrl() : "",
                "skillGaps", gaps)));
    }

    @GetMapping("/skill-gaps")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSkillGaps(Authentication auth) {
        User user = getUser(auth);
        ExecutorProfile profile = executorProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Executor profile not found"));
        return ResponseEntity.ok(ApiResponse.success(
                aiService.analyzeSkillGaps(profile.getSkills(), profile.getDomainPreference())));
    }

    @GetMapping("/certificates")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getCertificates(Authentication auth) {
        User user = getUser(auth);
        List<ProjectTeam> teams = projectTeamRepository.findByExecutor_IdAndStatus(user.getId(), TeamMemberStatus.ACTIVE);
        List<Map<String, Object>> certs = teams.stream()
                .map(t -> Map.<String, Object>of(
                        "certificateId", "XUB-CERT-" + t.getProject().getId() + "-" + user.getId(),
                        "executorName", user.getName(),
                        "projectTitle", t.getProject().getTitle(),
                        "sector", t.getProject().getSector(),
                        "roleTitle", t.getRoleTitle(),
                        "status", t.getProject().getStatus().name(),
                        "issuedAt", t.getJoinedAt().toString()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(certs));
    }

    private TaskDto toTaskDto(Task t) {
        return TaskDto.builder()
                .id(t.getId())
                .projectId(t.getProject().getId())
                .projectName(t.getProject().getTitle())
                .milestoneTitle(t.getMilestone() != null ? t.getMilestone().getTitle() : null)
                .title(t.getTitle())
                .description(t.getDescription())
                .estimatedHours(t.getEstimatedHours())
                .requiredSkills(t.getRequiredSkills())
                .steps(t.getSteps())
                .status(t.getStatus())
                .aiGuidance(t.getAiGuidance())
                .createdAt(t.getCreatedAt())
                .build();
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
