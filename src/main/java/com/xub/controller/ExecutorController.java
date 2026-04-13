package com.xub.controller;

import com.xub.dto.*;
import com.xub.model.*;
import com.xub.model.enums.TaskStatus;
import com.xub.model.enums.TeamMemberStatus;
import com.xub.repository.*;
import com.xub.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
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

        @GetMapping("/projects/matched")
        public ResponseEntity<ApiResponse<List<Object>>> getMatchedProjects(Authentication auth) {
                User user = getUser(auth);
                List<ProjectTeam> teams = projectTeamRepository.findByExecutor_IdAndStatus(
                                user.getId(), TeamMemberStatus.ACTIVE);

                List<Object> projects = teams.stream()
                                .map(t -> java.util.Map.of(
                                                "projectId", t.getProject().getId(),
                                                "projectTitle", t.getProject().getTitle(),
                                                "roleTitle", t.getRoleTitle(),
                                                "budget", t.getBudget(),
                                                "status", t.getStatus()))
                                .collect(Collectors.toList());

                return ResponseEntity.ok(ApiResponse.success(projects));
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

        @PostMapping("/task/step/complete")
        public ResponseEntity<ApiResponse<String>> completeTaskStep(
                        @RequestParam Long taskId,
                        @RequestParam Integer stepIndex) {
                Task task = taskRepository.findById(taskId)
                                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
                // In production, update the JSONB steps array
                return ResponseEntity.ok(ApiResponse.success("Step completed", null));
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

                EarningsResponse response = EarningsResponse.builder()
                                .totalEarnings(totalEarnings)
                                .totalFees(totalFees)
                                .thisMonthEarnings(totalEarnings) // Simplified
                                .completedProjects(profile.getCompletedProjects())
                                .rating(profile.getRating().doubleValue())
                                .recentEarnings(recentEarnings)
                                .build();

                return ResponseEntity.ok(ApiResponse.success(response));
        }

        private TaskDto toTaskDto(Task t) {
                return TaskDto.builder()
                                .id(t.getId())
                                .projectId(t.getProject().getId())
                                .projectName(t.getProject().getTitle())
                                .milestoneTitle(t.getMilestone() != null ? t.getMilestone().getTitle() : null)
                                .title(t.getTitle())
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
