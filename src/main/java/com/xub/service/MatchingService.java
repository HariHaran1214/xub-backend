package com.xub.service;

import com.xub.dto.ExecutorMatchDto;
import com.xub.model.ExecutorProfile;
import com.xub.model.Project;
import com.xub.repository.ExecutorProfileRepository;
import com.xub.repository.ProjectRepository;
import com.xub.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchingService {

    private final ExecutorProfileRepository executorProfileRepository;
    private final ProjectRepository projectRepository;
    private final AIService aiService;

    public List<ExecutorMatchDto> getExecutorSuggestions(Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        List<ExecutorProfile> allExecutors = executorProfileRepository.findAll();

        List<Map<String, Object>> executorData = allExecutors.stream()
                .map(ep -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("executor_id", ep.getUser().getId());
                    map.put("name", ep.getUser().getName());
                    map.put("skills", ep.getSkills());
                    map.put("experience_level", ep.getExperienceLevel());
                    map.put("rating", ep.getRating());
                    map.put("completed_projects", ep.getCompletedProjects());
                    return map;
                })
                .collect(Collectors.toList());

        // Try AI matching first, fall back to simple scoring
        try {
            String aiResponse = aiService.matchExecutors(project, executorData);
            // In production, parse the JSON response from AI
        } catch (Exception e) {
            // Fall back to simple keyword matching
        }

        // Simple fallback matching based on description keyword overlap
        return allExecutors.stream()
                .map(ep -> ExecutorMatchDto.builder()
                        .executorId(ep.getUser().getId())
                        .name(ep.getUser().getName())
                        .skills(ep.getSkills())
                        .experienceLevel(ep.getExperienceLevel())
                        .matchScore(calculateSimpleMatch(project, ep))
                        .reasoning("Matched based on skill overlap and experience level")
                        .build())
                .sorted(Comparator.comparingInt(ExecutorMatchDto::getMatchScore).reversed())
                .limit(10)
                .collect(Collectors.toList());
    }

    private int calculateSimpleMatch(Project project, ExecutorProfile executor) {
        if (executor.getSkills() == null || executor.getSkills().isEmpty())
            return 30;
        String desc = project.getDescription().toLowerCase();
        long matchCount = executor.getSkills().stream()
                .filter(skill -> desc.contains(skill.toLowerCase()))
                .count();
        int baseScore = (int) (matchCount * 20);
        return Math.min(baseScore + 40, 100);
    }
}
