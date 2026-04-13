package com.xub.controller;

import com.xub.dto.*;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.model.enums.ProjectStatus;
import com.xub.repository.*;
import com.xub.service.NotificationService;
import com.xub.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/expert")
@PreAuthorize("hasRole('EXPERT')")
@RequiredArgsConstructor
public class ExpertController {

        private final UserRepository userRepository;
        private final ProjectRepository projectRepository;
        private final ExpertProfileRepository expertProfileRepository;
        private final EarningRepository earningRepository;
        private final NotificationService notificationService;

        @GetMapping("/reviews/pending")
        public ResponseEntity<ApiResponse<List<PendingReviewDto>>> getPendingReviews() {
                List<PendingReviewDto> reviews = projectRepository.findByStatus(ProjectStatus.UNDER_REVIEW)
                                .stream()
                                .map(p -> PendingReviewDto.builder()
                                                .projectId(p.getId())
                                                .projectTitle(p.getTitle())
                                                .sector(p.getSector())
                                                .description(p.getDescription())
                                                .fundRequired(p.getFundRequired())
                                                .aiScore(p.getAiScore())
                                                .aiSummary(p.getAiSummary())
                                                .ideatorName(p.getIdeator().getName())
                                                .submittedAt(p.getCreatedAt())
                                                .build())
                                .collect(Collectors.toList());
                return ResponseEntity.ok(ApiResponse.success(reviews));
        }

        @PostMapping("/review/submit")
        public ResponseEntity<ApiResponse<String>> submitReview(
                        Authentication auth,
                        @Valid @RequestBody ReviewSubmitRequest request) {
                User expert = getUser(auth);
                Project project = projectRepository.findById(request.getProjectId())
                                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

                project.setExpert(expert);
                project.setExpertScore(request.getOverallScore());

                String notes = String.format("Strengths: %s\nWeaknesses: %s\nMarket Fit: %s\nRecommendation: %s",
                                request.getStrengths(), request.getWeaknesses(),
                                request.getMarketFit(), request.getRecommendation());
                project.setExpertNotes(notes);

                if (request.getApproved()) {
                        project.setStatus(ProjectStatus.APPROVED);
                        notificationService.sendNotification(
                                        project.getIdeator().getId(),
                                        "PROJECT_APPROVED",
                                        "Project Approved!",
                                        String.format("Your project '%s' has been approved by expert %s with score %d/100",
                                                        project.getTitle(), expert.getName(),
                                                        request.getOverallScore()));
                } else {
                        project.setStatus(ProjectStatus.REJECTED);
                        notificationService.sendNotification(
                                        project.getIdeator().getId(),
                                        "PROJECT_REJECTED",
                                        "Project Review Complete",
                                        String.format("Your project '%s' was not approved. Review notes available.",
                                                        project.getTitle()));
                }

                projectRepository.save(project);

                // Update expert profile
                var profile = expertProfileRepository.findByUser_Id(expert.getId());
                profile.ifPresent(ep -> {
                        ep.setTotalReviews(ep.getTotalReviews() + 1);
                        expertProfileRepository.save(ep);
                });

                return ResponseEntity.ok(ApiResponse.success("Review submitted",
                                request.getApproved() ? "Project approved" : "Project rejected"));
        }

        @GetMapping("/earnings")
        public ResponseEntity<ApiResponse<EarningsResponse>> getEarnings(Authentication auth) {
                User user = getUser(auth);
                Long totalEarnings = earningRepository.totalEarningsByUser(user.getId());
                List<EarningItemDto> recent = earningRepository.findByUser_Id(user.getId())
                                .stream()
                                .map(e -> EarningItemDto.builder()
                                                .id(e.getId())
                                                .amount(e.getAmount())
                                                .netAmount(e.getNetAmount())
                                                .type(e.getType())
                                                .createdAt(e.getCreatedAt())
                                                .build())
                                .collect(Collectors.toList());

                var profile = expertProfileRepository.findByUser_Id(user.getId())
                                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

                EarningsResponse response = EarningsResponse.builder()
                                .totalEarnings(totalEarnings)
                                .totalFees(0L)
                                .thisMonthEarnings(totalEarnings)
                                .completedProjects(profile.getTotalReviews())
                                .rating(profile.getRating() != null ? profile.getRating().doubleValue() : 0.0)
                                .recentEarnings(recent)
                                .build();

                return ResponseEntity.ok(ApiResponse.success(response));
        }

        private User getUser(Authentication auth) {
                return userRepository.findByEmail(auth.getName())
                                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        }
}
