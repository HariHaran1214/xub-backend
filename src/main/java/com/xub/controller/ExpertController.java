package com.xub.controller;

import com.xub.dto.*;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.Earning;
import com.xub.model.PayoutRequest;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.model.enums.EarningType;
import com.xub.model.enums.PayoutStatus;
import com.xub.model.enums.ProjectStatus;
import com.xub.repository.*;
import com.xub.service.AIService;
import com.xub.service.AuditService;
import com.xub.service.NotificationService;
import com.xub.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/expert")
@PreAuthorize("hasRole('EXPERT')")
@RequiredArgsConstructor
public class ExpertController {

    private static final long DEFAULT_REVIEW_FEE_INR = 5000L;

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ExpertProfileRepository expertProfileRepository;
    private final EarningRepository earningRepository;
    private final PayoutRequestRepository payoutRequestRepository;
    private final AiChatSessionRepository aiChatSessionRepository;
    private final NotificationService notificationService;
    private final PaymentService paymentService;
    private final AIService aiService;
    private final AuditService auditService;

    @GetMapping("/reviews/pending")
    public ResponseEntity<ApiResponse<List<PendingReviewDto>>> getPendingReviews() {
        List<PendingReviewDto> reviews = projectRepository.findByStatus(ProjectStatus.UNDER_REVIEW)
                .stream()
                .map(p -> {
                    ZonedDateTime start = p.getExpertAssignedAt() != null ? p.getExpertAssignedAt() : p.getCreatedAt();
                    long elapsedHours = start != null ? Duration.between(start, ZonedDateTime.now()).toHours() : 0;
                    long slaRemaining = Math.max(0L, 48L - elapsedHours);
                    return PendingReviewDto.builder()
                            .projectId(p.getId())
                            .projectTitle(p.getTitle())
                            .sector(p.getSector())
                            .description(p.getDescription())
                            .targetMarket(p.getTargetMarket())
                            .timelineMonths(p.getTimelineMonths())
                            .fundRequired(p.getFundRequired())
                            .aiScore(p.getAiScore())
                            .aiSummary(p.getAiSummary())
                            .aiValidationReport(p.getAiValidationReport())
                            .ideatorName(p.getIdeator().getName())
                            .slaHoursRemaining(slaRemaining)
                            .submittedAt(p.getCreatedAt())
                            .build();
                })
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(reviews));
    }

    @PostMapping("/review/submit")
    @Transactional
    public ResponseEntity<ApiResponse<String>> submitReview(
            Authentication auth,
            @Valid @RequestBody ReviewSubmitRequest request) {
        User expert = getUser(auth);
        Project project = projectRepository.findById(request.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        project.setExpert(expert);
        project.setExpertScore(request.getOverallScore());
        project.setReviewedAt(ZonedDateTime.now());

        String notes = String.format(
                "Market Fit (%s/10): %s\nTechnical Feasibility: %s/10 | Team Readiness: %s/10 | Financial Realism: %s/10\nStrengths: %s\nWeaknesses: %s\nRecommendation: %s",
                request.getMarketFitScore() != null ? request.getMarketFitScore() : "-",
                request.getMarketFit() != null ? request.getMarketFit() : "-",
                request.getTechnicalFeasibilityScore() != null ? request.getTechnicalFeasibilityScore() : "-",
                request.getTeamReadinessScore() != null ? request.getTeamReadinessScore() : "-",
                request.getFinancialRealismScore() != null ? request.getFinancialRealismScore() : "-",
                request.getStrengths() != null ? request.getStrengths() : "-",
                request.getWeaknesses() != null ? request.getWeaknesses() : "-",
                request.getRecommendation() != null ? request.getRecommendation() : "-");
        project.setExpertNotes(notes);

        String verdict = request.getVerdict() != null
                ? request.getVerdict().toUpperCase()
                : (Boolean.TRUE.equals(request.getApproved()) ? "APPROVE" : "REJECT");

        switch (verdict) {
            case "APPROVE" -> {
                project.setStatus(ProjectStatus.APPROVED);
                notificationService.sendNotification(
                        project.getIdeator().getId(),
                        "PROJECT_APPROVED",
                        "Project Approved!",
                        String.format("Your project '%s' has been approved by expert %s (%d/100) and listed to investors.",
                                project.getTitle(), expert.getName(), request.getOverallScore()),
                        "IMPORTANT",
                        "/dashboard/ideator");
            }
            case "REQUEST_REVISION" -> {
                project.setStatus(ProjectStatus.REVISION_REQUESTED);
                project.setRevisionNotes(request.getRecommendation() != null ? request.getRecommendation() : notes);
                notificationService.sendNotification(
                        project.getIdeator().getId(),
                        "REVISION_REQUESTED",
                        "Revision Requested by Expert",
                        String.format("Expert %s requested revisions on '%s': %s",
                                expert.getName(), project.getTitle(),
                                request.getRecommendation() != null ? request.getRecommendation() : "See expert notes."),
                        "IMPORTANT",
                        "/dashboard/ideator");
            }
            default -> {
                project.setStatus(ProjectStatus.REJECTED);
                notificationService.sendNotification(
                        project.getIdeator().getId(),
                        "PROJECT_REJECTED",
                        "Project Review Complete",
                        String.format("Your project '%s' was not approved. Review feedback is available.",
                                project.getTitle()),
                        "IMPORTANT",
                        "/dashboard/ideator");
            }
        }

        projectRepository.save(project);
        notificationService.broadcastProjectStatus(project.getId(), project.getStatus().name(), "Expert validation: " + verdict);

        // Credit expert review fee & increment review count
        earningRepository.save(Earning.builder()
                .user(expert)
                .project(project)
                .amount(DEFAULT_REVIEW_FEE_INR)
                .feeDeducted(0L)
                .netAmount(DEFAULT_REVIEW_FEE_INR)
                .type(EarningType.REVIEW_FEE)
                .build());

        expertProfileRepository.findByUser_Id(expert.getId()).ifPresent(ep -> {
            ep.setTotalReviews(ep.getTotalReviews() + 1);
            expertProfileRepository.save(ep);
        });

        auditService.log(expert.getId(), "EXPERT_REVIEW_" + verdict, "PROJECT", project.getId(),
                "Score " + request.getOverallScore());

        return ResponseEntity.ok(ApiResponse.success("Review submitted", "Verdict: " + verdict));
    }

    @PostMapping("/review/decline")
    @Transactional
    public ResponseEntity<ApiResponse<String>> declineReview(
            Authentication auth,
            @RequestParam Long projectId,
            @RequestParam(required = false) String reason) {
        User expert = getUser(auth);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (project.getExpert() != null && project.getExpert().getId().equals(expert.getId())) {
            project.setExpert(null);
            projectRepository.save(project);
        }
        auditService.log(expert.getId(), "EXPERT_REVIEW_DECLINED", "PROJECT", projectId, reason);
        return ResponseEntity.ok(ApiResponse.success("Review assignment declined", null));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<ProjectDto>>> getReviewHistory(Authentication auth) {
        User expert = getUser(auth);
        List<ProjectDto> reviewed = projectRepository.findByExpert_Id(expert.getId()).stream()
                .filter(p -> p.getStatus() != ProjectStatus.UNDER_REVIEW)
                .map(p -> ProjectDto.builder()
                        .id(p.getId())
                        .title(p.getTitle())
                        .sector(p.getSector())
                        .status(p.getStatus())
                        .aiScore(p.getAiScore())
                        .expertScore(p.getExpertScore())
                        .expertNotes(p.getExpertNotes())
                        .ideatorName(p.getIdeator().getName())
                        .fundRequired(p.getFundRequired())
                        .createdAt(p.getCreatedAt())
                        .build())
                .toList();
        return ResponseEntity.ok(ApiResponse.success(reviewed));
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

        var profile = expertProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        EarningsResponse response = EarningsResponse.builder()
                .totalEarnings(totalEarnings)
                .totalFees(0L)
                .thisMonthEarnings(totalEarnings)
                .availableBalance(availableBalance)
                .pendingEarnings(0L)
                .completedProjects(profile.getTotalReviews())
                .rating(profile.getRating() != null ? profile.getRating().doubleValue() : 0.0)
                .badges(profile.getBadges() != null ? profile.getBadges() : List.of("XUB Verified Expert"))
                .recentEarnings(recent)
                .payoutHistory(payouts.stream()
                        .map(p -> Map.<String, Object>of(
                                "id", p.getId(),
                                "amount", p.getAmount(),
                                "status", p.getStatus().name(),
                                "reference", p.getRazorpayPayoutId() != null ? p.getRazorpayPayoutId() : "",
                                "requestedAt", p.getRequestedAt().toString()))
                        .toList())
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

    @GetMapping("/market-brief")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMarketBrief(
            @RequestParam String sector,
            @RequestParam(required = false) String context) {
        return ResponseEntity.ok(ApiResponse.success(aiService.generateMarketBrief(sector, context)));
    }

    @GetMapping("/ai-sessions/shared")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSharedAiSessions() {
        List<Map<String, Object>> list = aiChatSessionRepository.findBySharedWithExpertTrueOrderByUpdatedAtDesc()
                .stream()
                .map(s -> Map.<String, Object>of(
                        "id", s.getId(),
                        "title", s.getTitle() != null ? s.getTitle() : "Shared Session",
                        "sessionType", s.getSessionType().name(),
                        "userName", s.getUser().getName(),
                        "projectTitle", s.getProject() != null ? s.getProject().getTitle() : "General",
                        "createdAt", s.getCreatedAt() != null ? s.getCreatedAt().toString() : ""))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
