package com.xub.service;

import com.xub.dto.ExecutorMatchDto;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.ExecutorProfile;
import com.xub.model.Project;
import com.xub.repository.ExecutorProfileRepository;
import com.xub.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchingService {

    private final ExecutorProfileRepository executorProfileRepository;
    private final ProjectRepository projectRepository;

    public List<ExecutorMatchDto> getExecutorSuggestions(Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        List<ExecutorProfile> allExecutors = executorProfileRepository.findAll();

        return allExecutors.stream()
                .map(ep -> {
                    MatchResult result = scoreExecutor(project, ep);
                    return ExecutorMatchDto.builder()
                            .executorId(ep.getUser().getId())
                            .name(ep.getUser().getName())
                            .skills(ep.getSkills() != null ? ep.getSkills() : List.of())
                            .experienceLevel(ep.getExperienceLevel())
                            .matchScore(result.score())
                            .reasoning(result.reasoning())
                            .build();
                })
                .sorted(Comparator.comparingInt(ExecutorMatchDto::getMatchScore).reversed())
                .limit(10)
                .collect(Collectors.toList());
    }

    private record MatchResult(int score, String reasoning) {
    }

    private MatchResult scoreExecutor(Project project, ExecutorProfile executor) {
        List<String> execSkills = executor.getSkills() != null ? executor.getSkills() : List.of();
        if (execSkills.isEmpty()) {
            return new MatchResult(42, "Available executor; add skill tags for stronger matching");
        }

        StringBuilder projectCorpus = new StringBuilder();
        if (project.getTitle() != null) projectCorpus.append(project.getTitle()).append(' ');
        if (project.getSector() != null) projectCorpus.append(project.getSector()).append(' ');
        if (project.getDescription() != null) projectCorpus.append(project.getDescription()).append(' ');
        if (project.getRequiredSkills() != null) {
            projectCorpus.append(String.join(" ", project.getRequiredSkills()));
        }
        String corpusLower = projectCorpus.toString().toLowerCase();

        List<String> matched = execSkills.stream()
                .filter(skill -> corpusLower.contains(skill.toLowerCase()))
                .toList();

        int score = 45 + (matched.size() * 15);
        if (executor.getDomainPreference() != null && project.getSector() != null
                && executor.getDomainPreference().equalsIgnoreCase(project.getSector())) {
            score += 12;
        }
        if (executor.getRating() != null) {
            score += Math.min(10, executor.getRating().intValue() * 2);
        }
        if (executor.getCompletedProjects() != null && executor.getCompletedProjects() > 0) {
            score += Math.min(8, executor.getCompletedProjects() * 2);
        }
        score = Math.min(99, score);

        String reasoning = matched.isEmpty()
                ? String.format("Experienced %s builder (rating %.1f★) suited for %s",
                executor.getExperienceLevel() != null ? executor.getExperienceLevel() : "full-stack",
                executor.getRating() != null ? executor.getRating().doubleValue() : 4.0,
                project.getSector())
                : String.format("Matched on %s (%d skill hits · %.1f★ rating)",
                String.join(", ", matched), matched.size(),
                executor.getRating() != null ? executor.getRating().doubleValue() : 4.0);

        return new MatchResult(score, reasoning);
    }
}
