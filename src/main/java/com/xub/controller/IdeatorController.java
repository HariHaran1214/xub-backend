package com.xub.controller;

import com.xub.dto.*;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.FundService;
import com.xub.service.MatchingService;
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
@RequestMapping("/api/ideator")
@PreAuthorize("hasRole('IDEATOR')")
@RequiredArgsConstructor
public class IdeatorController {

    private final ProjectService projectService;
    private final FundService fundService;
    private final MatchingService matchingService;
    private final UserRepository userRepository;

    @PostMapping("/project/submit")
    public ResponseEntity<ApiResponse<ProjectDto>> submitProject(
            Authentication auth,
            @Valid @RequestBody ProjectSubmitRequest request) {
        User user = getUser(auth);
        ProjectDto project = projectService.submitProject(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Project submitted for review", project));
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

    @GetMapping("/team/suggestions")
    public ResponseEntity<ApiResponse<List<ExecutorMatchDto>>> getTeamSuggestions(
            @RequestParam Long projectId) {
        return ResponseEntity.ok(ApiResponse.success(matchingService.getExecutorSuggestions(projectId)));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
