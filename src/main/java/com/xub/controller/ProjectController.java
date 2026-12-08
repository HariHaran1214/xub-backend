package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.dto.ProjectDto;
import com.xub.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<ProjectDto>>> searchProjects(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sector,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false, defaultValue = "newest") String sort) {
        return ResponseEntity.ok(ApiResponse.success(
                projectService.searchProjects(q, sector, status, riskLevel, minScore, sort)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectDto>> getProjectDetail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(projectService.getProjectById(id)));
    }
}

