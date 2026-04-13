package com.xub.service;

import com.xub.dto.ProjectDto;
import com.xub.dto.ProjectSubmitRequest;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.model.enums.ProjectStatus;
import com.xub.repository.ProjectRepository;
import com.xub.repository.ProjectTeamRepository;
import com.xub.repository.UserRepository;
import com.xub.model.enums.TeamMemberStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectTeamRepository projectTeamRepository;
    private final AIService aiService;
    private final NotificationService notificationService;

    @Transactional
    public ProjectDto submitProject(Long ideatorId, ProjectSubmitRequest request) {
        User ideator = userRepository.findById(ideatorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Project project = Project.builder()
                .ideator(ideator)
                .title(request.getTitle())
                .sector(request.getSector())
                .description(request.getDescription())
                .fundRequired(request.getFundRequired())
                .status(ProjectStatus.UNDER_REVIEW)
                .build();

        project = projectRepository.save(project);

        // Trigger async AI pre-scoring
        try {
            var aiScore = aiService.prescoreProject(project);
            project.setAiScore(aiScore.score());
            project.setAiSummary(aiScore.summary());
            projectRepository.save(project);
        } catch (Exception e) {
            // AI scoring failed, project still submitted for manual review
        }

        return toDto(project);
    }

    public List<ProjectDto> getRecommendedProjects() {
        return projectRepository.findRecommendedProjects()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public ProjectDto getProjectById(Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        return toDto(project);
    }

    public List<ProjectDto> getProjectsByIdeator(Long ideatorId) {
        return projectRepository.findByIdeator_Id(ideatorId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public List<ProjectDto> getPendingReviewProjects() {
        return projectRepository.findByStatus(ProjectStatus.UNDER_REVIEW)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private ProjectDto toDto(Project p) {
        long teamCount = projectTeamRepository.countByProject_IdAndStatus(p.getId(), TeamMemberStatus.ACTIVE);
        return ProjectDto.builder()
                .id(p.getId())
                .title(p.getTitle())
                .sector(p.getSector())
                .description(p.getDescription())
                .fundRequired(p.getFundRequired())
                .status(p.getStatus())
                .aiScore(p.getAiScore())
                .aiSummary(p.getAiSummary())
                .expertScore(p.getExpertScore())
                .expertNotes(p.getExpertNotes())
                .ideatorName(p.getIdeator().getName())
                .ideatorId(p.getIdeator().getId())
                .teamCount(teamCount)
                .riskLevel(calculateRiskLevel(p.getAiScore()))
                .roiPotential(calculateRoiPotential(p.getAiScore()))
                .createdAt(p.getCreatedAt())
                .build();
    }

    private String calculateRiskLevel(Integer aiScore) {
        if (aiScore == null)
            return "Unknown";
        if (aiScore >= 80)
            return "Low";
        if (aiScore >= 60)
            return "Medium";
        return "High";
    }

    private String calculateRoiPotential(Integer aiScore) {
        if (aiScore == null)
            return "Unknown";
        if (aiScore >= 85)
            return "Very High";
        if (aiScore >= 70)
            return "High";
        if (aiScore >= 50)
            return "Medium";
        return "Low";
    }
}
