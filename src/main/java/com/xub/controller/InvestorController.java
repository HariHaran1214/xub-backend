package com.xub.controller;

import com.xub.dto.*;
import com.xub.model.User;
import com.xub.model.InvestorProfile;
import com.xub.repository.InvestorProfileRepository;
import com.xub.repository.InvestmentRepository;
import com.xub.repository.UserRepository;
import com.xub.service.FundService;
import com.xub.service.ProjectService;
import com.xub.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<InvestorDashboardResponse>> getDashboard(Authentication auth) {
        User user = getUser(auth);
        InvestorProfile profile = investorProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        Long activeInvestments = investmentRepository.countActiveInvestments(user.getId());
        List<ProjectDto> recommended = projectService.getRecommendedProjects();
        List<FundRequestDto> pendingRequests = fundService.getPendingFundRequestsForInvestor(user.getId());

        InvestorDashboardResponse dashboard = InvestorDashboardResponse.builder()
                .portfolioValue(profile.getPortfolioValue())
                .totalInvested(profile.getTotalInvested())
                .activeInvestments(activeInvestments)
                .pendingApprovals((long) pendingRequests.size())
                .monthlyChangePercent(12.5)
                .recommendedProjects(recommended)
                .pendingFundRequests(pendingRequests)
                .build();

        return ResponseEntity.ok(ApiResponse.success(dashboard));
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
            @RequestParam Long fundRequestId) {
        User user = getUser(auth);
        fundService.rejectFundRequest(user.getId(), fundRequestId);
        return ResponseEntity.ok(ApiResponse.success("Fund request rejected", null));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
