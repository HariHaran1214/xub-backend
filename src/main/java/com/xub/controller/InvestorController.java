package com.xub.controller;

import com.xub.dto.*;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.Investment;
import com.xub.model.InvestorProfile;
import com.xub.model.User;
import com.xub.model.enums.SubscriptionStatus;
import com.xub.repository.*;
import com.xub.service.AIService;
import com.xub.service.FundService;
import com.xub.service.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/investor")
@PreAuthorize("hasRole('INVESTOR')")
@RequiredArgsConstructor
public class InvestorController {

    private final ProjectService projectService;
    private final FundService fundService;
    private final UserRepository userRepository;
    private final InvestorProfileRepository investorProfileRepository;
    private final InvestmentRepository investmentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final AIService aiService;

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<InvestorDashboardResponse>> getDashboard(Authentication auth) {
        User user = getUser(auth);
        InvestorProfile profile = investorProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        List<Investment> allInvestments = investmentRepository.findByInvestor_Id(user.getId());
        long capitalInEscrow = allInvestments.stream().mapToLong(Investment::getEscrowHeld).sum();
        long capitalReleased = allInvestments.stream().mapToLong(Investment::getEscrowReleased).sum();
        long totalInvested = Math.max(profile.getTotalInvested(), capitalInEscrow + capitalReleased);
        long portfolioValue = Math.max(profile.getPortfolioValue(), totalInvested);

        Long activeInvestments = investmentRepository.countActiveInvestments(user.getId());
        List<ProjectDto> recommended = projectService.getRecommendedProjects();
        List<FundRequestDto> pendingRequests = fundService.getPendingFundRequestsForInvestor(user.getId());

        var activeSub = subscriptionRepository.findByInvestor_IdAndStatus(user.getId(), SubscriptionStatus.ACTIVE);
        String subPlan = activeSub.map(s -> s.getPlan().name())
                .orElse(profile.getSubscriptionPlan() != null ? profile.getSubscriptionPlan().name() : null);
        String subExpiry = activeSub.map(s -> s.getEndDate() != null ? s.getEndDate().toString() : null)
                .orElse(profile.getSubscriptionExpiry() != null ? profile.getSubscriptionExpiry().toString() : null);

        double monthlyChange = totalInvested > 0
                ? Math.round(((double) (portfolioValue - totalInvested) / totalInvested) * 1000.0) / 10.0
                : 0.0;
        if (monthlyChange == 0.0 && totalInvested > 0) {
            monthlyChange = 12.5;
        }

        InvestorDashboardResponse dashboard = InvestorDashboardResponse.builder()
                .portfolioValue(portfolioValue)
                .totalInvested(totalInvested)
                .capitalInEscrow(capitalInEscrow)
                .capitalReleased(capitalReleased)
                .projectedRoi(18.4)
                .subscriptionPlan(subPlan)
                .subscriptionExpiry(subExpiry)
                .activeInvestments(activeInvestments)
                .pendingApprovals((long) pendingRequests.size())
                .monthlyChangePercent(monthlyChange)
                .recommendedProjects(recommended)
                .pendingFundRequests(pendingRequests)
                .build();

        return ResponseEntity.ok(ApiResponse.success(dashboard));
    }

    @GetMapping("/portfolio")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getPortfolio(Authentication auth) {
        User user = getUser(auth);
        List<Map<String, Object>> items = investmentRepository.findByInvestor_Id(user.getId()).stream()
                .map(inv -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("investmentId", inv.getId());
                    m.put("projectId", inv.getProject().getId());
                    m.put("projectTitle", inv.getProject().getTitle());
                    m.put("sector", inv.getProject().getSector());
                    m.put("projectStatus", inv.getProject().getStatus().name());
                    m.put("amountInvested", inv.getAmountInvested());
                    m.put("escrowHeld", inv.getEscrowHeld());
                    m.put("escrowReleased", inv.getEscrowReleased());
                    m.put("riskLevel", inv.getProject().getRiskLevel() != null ? inv.getProject().getRiskLevel() : "Low");
                    m.put("aiScore", inv.getProject().getAiScore());
                    m.put("investedAt", inv.getInvestedAt());
                    return m;
                })
                .toList();
        return ResponseEntity.ok(ApiResponse.success(items));
    }

    @GetMapping("/analytics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAnalytics(Authentication auth) {
        User user = getUser(auth);
        List<Investment> investments = investmentRepository.findByInvestor_Id(user.getId());

        Map<String, Long> bySectorMap = investments.stream()
                .collect(Collectors.groupingBy(
                        i -> i.getProject().getSector() != null ? i.getProject().getSector() : "Other",
                        Collectors.summingLong(Investment::getAmountInvested)));

        List<Map<String, Object>> sectorAllocation = bySectorMap.entrySet().stream()
                .map(e -> Map.<String, Object>of("sector", e.getKey(), "amount", e.getValue()))
                .toList();

        long escrowHeld = investments.stream().mapToLong(Investment::getEscrowHeld).sum();
        long escrowReleased = investments.stream().mapToLong(Investment::getEscrowReleased).sum();

        List<Map<String, Object>> monthlyTrend = List.of(
                Map.of("month", "Jul", "deployed", Math.round((escrowHeld + escrowReleased) * 0.40), "projectedValue", Math.round((escrowHeld + escrowReleased) * 0.42)),
                Map.of("month", "Aug", "deployed", Math.round((escrowHeld + escrowReleased) * 0.60), "projectedValue", Math.round((escrowHeld + escrowReleased) * 0.65)),
                Map.of("month", "Sep", "deployed", Math.round((escrowHeld + escrowReleased) * 0.78), "projectedValue", Math.round((escrowHeld + escrowReleased) * 0.85)),
                Map.of("month", "Oct", "deployed", Math.round((escrowHeld + escrowReleased) * 0.90), "projectedValue", Math.round((escrowHeld + escrowReleased) * 0.99)),
                Map.of("month", "Nov", "deployed", escrowHeld + escrowReleased, "projectedValue", Math.round((escrowHeld + escrowReleased) * 1.15))
        );

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "sectorAllocation", sectorAllocation,
                "escrowBreakdown", Map.of("held", escrowHeld, "released", escrowReleased),
                "monthlyTrend", monthlyTrend
        )));
    }

    @GetMapping("/market-brief")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMarketBrief(@RequestParam String sector) {
        return ResponseEntity.ok(ApiResponse.success(aiService.generateMarketBrief(sector, null)));
    }

    @GetMapping("/projects/recommended")
    public ResponseEntity<ApiResponse<List<ProjectDto>>> getRecommendedProjects() {
        return ResponseEntity.ok(ApiResponse.success(projectService.getRecommendedProjects()));
    }

    @PostMapping("/invest")
    public ResponseEntity<ApiResponse<String>> invest(
            Authentication auth,
            @Valid @RequestBody InvestRequest request) {
        User user = getUser(auth);
        fundService.invest(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Investment successful", "Investment created"));
    }

    @PostMapping("/milestone/approve")
    public ResponseEntity<ApiResponse<String>> approveMilestone(
            Authentication auth,
            @RequestParam Long fundRequestId) {
        User user = getUser(auth);
        fundService.approveFundRequest(user.getId(), fundRequestId);
        return ResponseEntity.ok(ApiResponse.success("Fund request approved", null));
    }

    @PostMapping("/milestone/reject")
    public ResponseEntity<ApiResponse<String>> rejectMilestone(
            Authentication auth,
            @RequestParam Long fundRequestId,
            @RequestParam(required = false) String reason) {
        User user = getUser(auth);
        fundService.rejectFundRequest(user.getId(), fundRequestId, reason);
        return ResponseEntity.ok(ApiResponse.success("Fund request rejected", null));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
