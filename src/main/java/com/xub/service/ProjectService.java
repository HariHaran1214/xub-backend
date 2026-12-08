package com.xub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.*;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.*;
import com.xub.model.enums.MilestoneStatus;
import com.xub.model.enums.ProjectStatus;
import com.xub.model.enums.TeamMemberStatus;
import com.xub.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectTeamRepository projectTeamRepository;
    private final MilestoneRepository milestoneRepository;
    private final ExpertProfileRepository expertProfileRepository;
    private final AIService aiService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional
    public ProjectDto submitProject(Long ideatorId, ProjectSubmitRequest request) {
        User ideator = userRepository.findById(ideatorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String docUrlsJson = "[]";
        if (request.getDocumentUrls() != null && !request.getDocumentUrls().isEmpty()) {
            try {
                docUrlsJson = objectMapper.writeValueAsString(request.getDocumentUrls());
            } catch (Exception ignored) {
            }
        }

        Project project = Project.builder()
                .ideator(ideator)
                .title(request.getTitle())
                .sector(request.getSector())
                .description(request.getDescription())
                .fundRequired(request.getFundRequired())
                .targetMarket(request.getTargetMarket())
                .timelineMonths(request.getTimelineMonths() != null ? request.getTimelineMonths() : 6)
                .location(StringUtils.hasText(request.getLocation()) ? request.getLocation() : "India")
                .requiredSkills(request.getRequiredSkills() != null ? request.getRequiredSkills() : List.of())
                .documentUrls(docUrlsJson)
                .status(ProjectStatus.UNDER_REVIEW)
                .fundedAmount(0L)
                .build();

        project = projectRepository.save(project);

        // Save submitted milestones or generate standard 3-phase milestones
        if (request.getMilestones() != null && !request.getMilestones().isEmpty()) {
            for (ProjectSubmitRequest.MilestoneCreateDto m : request.getMilestones()) {
                if (!StringUtils.hasText(m.getTitle())) continue;
                milestoneRepository.save(Milestone.builder()
                        .project(project)
                        .title(m.getTitle())
                        .description(m.getDescription())
                        .fundAmount(m.getFundAmount() != null ? m.getFundAmount() : 0L)
                        .status(MilestoneStatus.PENDING)
                        .dueDate(ZonedDateTime.now().plusDays(m.getDueDaysFromNow() != null ? m.getDueDaysFromNow() : 45))
                        .build());
            }
        } else {
            long total = request.getFundRequired();
            long m1 = Math.round(total * 0.30);
            long m2 = Math.round(total * 0.40);
            long m3 = Math.max(0L, total - m1 - m2);
            milestoneRepository.saveAll(List.of(
                    Milestone.builder().project(project).title("Phase 1: Architecture & MVP Prototype")
                            .description("Core architecture, UI/UX & working prototype").fundAmount(m1)
                            .status(MilestoneStatus.IN_PROGRESS).dueDate(ZonedDateTime.now().plusDays(30)).build(),
                    Milestone.builder().project(project).title("Phase 2: Beta Build & Validation")
                            .description("Integration, pilot testing, and AI validation evidence").fundAmount(m2)
                            .status(MilestoneStatus.PENDING).dueDate(ZonedDateTime.now().plusDays(75)).build(),
                    Milestone.builder().project(project).title("Phase 3: Production Launch & Handover")
                            .description("Final deployment, security review, and monitoring").fundAmount(m3)
                            .status(MilestoneStatus.PENDING).dueDate(ZonedDateTime.now().plusDays(120)).build()
            ));
        }

        // Run AI Validation Agent
        try {
            var aiScore = aiService.prescoreProject(project);
            project.setAiScore(aiScore.score());
            project.setAiSummary(aiScore.summary());
            project.setAiValidationReport(aiScore.validationReportJson());
            project.setRiskLevel(aiScore.riskLevel());
            project.setRiskExplanation(aiScore.riskExplanation());
        } catch (Exception e) {
            log.warn("AI pre-scoring fallback for project {}: {}", project.getId(), e.getMessage());
            project.setAiScore(72);
            project.setRiskLevel("Medium");
        }

        // Expert Assignment Engine: auto-assign best matching expert by sector
        assignBestExpert(project);

        project = projectRepository.save(project);
        notificationService.broadcastProjectStatus(project.getId(), project.getStatus().name(), "Project submitted for expert review");
        auditService.log(ideatorId, "PROJECT_SUBMITTED", "PROJECT", project.getId(), project.getTitle());

        return toDto(project, true);
    }

    private void assignBestExpert(Project project) {
        List<ExpertProfile> experts = expertProfileRepository.findAll();
        if (experts.isEmpty()) return;

        String sectorLower = project.getSector() != null ? project.getSector().toLowerCase() : "";
        ExpertProfile best = experts.stream()
                .max(Comparator.comparingInt(ep -> {
                    int score = 0;
                    if (ep.getSpecialization() != null && ep.getSpecialization().toLowerCase().contains(sectorLower)) {
                        score += 50;
                    }
                    if (ep.getRating() != null) {
                        score += ep.getRating().intValue() * 5;
                    }
                    return score;
                }))
                .orElse(experts.get(0));

        project.setExpert(best.getUser());
        project.setExpertAssignedAt(ZonedDateTime.now());
        notificationService.sendNotification(
                best.getUser().getId(),
                "REVIEW_ASSIGNED",
                "New Project Assigned for Validation",
                String.format("Project '%s' (%s) has been assigned to you with AI pre-score %d/100.",
                        project.getTitle(), project.getSector(), project.getAiScore() != null ? project.getAiScore() : 70),
                "IMPORTANT",
                "/dashboard/expert");
    }

    public List<ProjectDto> getRecommendedProjects() {
        return projectRepository.findRecommendedProjects()
                .stream()
                .map(p -> toDto(p, false))
                .collect(Collectors.toList());
    }

    public List<ProjectDto> searchProjects(String q, String sector, String status, String riskLevel, Integer minScore, String sort) {
        List<Project> all = projectRepository.findMarketplaceProjects();
        String queryLower = StringUtils.hasText(q) ? q.trim().toLowerCase() : null;

        Comparator<Project> comparator = Comparator.comparing(Project::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        if ("highest_funded".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing(p -> p.getFundedAmount() != null ? p.getFundedAmount() : 0L, Comparator.reverseOrder());
        } else if ("lowest_risk".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing(p -> p.getAiScore() != null ? p.getAiScore() : 0, Comparator.reverseOrder());
        }

        return all.stream()
                .filter(p -> {
                    if (queryLower != null) {
                        boolean matchTitle = p.getTitle() != null && p.getTitle().toLowerCase().contains(queryLower);
                        boolean matchDesc = p.getDescription() != null && p.getDescription().toLowerCase().contains(queryLower);
                        boolean matchSector = p.getSector() != null && p.getSector().toLowerCase().contains(queryLower);
                        if (!matchTitle && !matchDesc && !matchSector) return false;
                    }
                    if (StringUtils.hasText(sector) && !"ALL".equalsIgnoreCase(sector)
                            && (p.getSector() == null || !p.getSector().equalsIgnoreCase(sector))) {
                        return false;
                    }
                    if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status)
                            && !p.getStatus().name().equalsIgnoreCase(status)) {
                        return false;
                    }
                    String computedRisk = p.getRiskLevel() != null ? p.getRiskLevel() : calculateRiskLevel(p.getAiScore());
                    if (StringUtils.hasText(riskLevel) && !"ALL".equalsIgnoreCase(riskLevel)
                            && !computedRisk.equalsIgnoreCase(riskLevel)) {
                        return false;
                    }
                    if (minScore != null && (p.getAiScore() == null || p.getAiScore() < minScore)) {
                        return false;
                    }
                    return true;
                })
                .sorted(comparator)
                .map(p -> toDto(p, false))
                .collect(Collectors.toList());
    }

    public ProjectDto getProjectById(Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        return toDto(project, true);
    }

    public List<ProjectDto> getProjectsByIdeator(Long ideatorId) {
        return projectRepository.findByIdeator_Id(ideatorId)
                .stream()
                .map(p -> toDto(p, true))
                .collect(Collectors.toList());
    }

    public List<ProjectDto> getPendingReviewProjects() {
        return projectRepository.findByStatus(ProjectStatus.UNDER_REVIEW)
                .stream()
                .map(p -> toDto(p, true))
                .collect(Collectors.toList());
    }

    public ProjectDto toDto(Project p, boolean includeDetails) {
        long teamCount = projectTeamRepository.countByProject_IdAndStatus(p.getId(), TeamMemberStatus.ACTIVE);
        String risk = p.getRiskLevel() != null ? p.getRiskLevel() : calculateRiskLevel(p.getAiScore());

        List<MilestoneDto> milestoneDtos = null;
        List<TeamMemberDto> teamDtos = null;
        if (includeDetails) {
            milestoneDtos = milestoneRepository.findByProject_IdOrderByIdAsc(p.getId()).stream()
                    .map(m -> MilestoneDto.builder()
                            .id(m.getId())
                            .projectId(p.getId())
                            .title(m.getTitle())
                            .description(m.getDescription())
                            .fundAmount(m.getFundAmount())
                            .status(m.getStatus())
                            .dueDate(m.getDueDate())
                            .completedAt(m.getCompletedAt())
                            .build())
                    .collect(Collectors.toList());

            teamDtos = projectTeamRepository.findByProject_Id(p.getId()).stream()
                    .map(t -> TeamMemberDto.builder()
                            .id(t.getId())
                            .projectId(p.getId())
                            .projectTitle(p.getTitle())
                            .executorId(t.getExecutor().getId())
                            .executorName(t.getExecutor().getName())
                            .roleTitle(t.getRoleTitle())
                            .budget(t.getBudget())
                            .status(t.getStatus())
                            .joinedAt(t.getJoinedAt())
                            .build())
                    .collect(Collectors.toList());
        }

        return ProjectDto.builder()
                .id(p.getId())
                .title(p.getTitle())
                .sector(p.getSector())
                .description(p.getDescription())
                .fundRequired(p.getFundRequired())
                .fundedAmount(p.getFundedAmount() != null ? p.getFundedAmount() : 0L)
                .status(p.getStatus())
                .aiScore(p.getAiScore())
                .aiSummary(p.getAiSummary())
                .aiValidationReport(p.getAiValidationReport())
                .expertScore(p.getExpertScore())
                .expertNotes(p.getExpertNotes())
                .ideatorName(p.getIdeator().getName())
                .ideatorId(p.getIdeator().getId())
                .teamCount(teamCount)
                .riskLevel(risk)
                .riskExplanation(p.getRiskExplanation())
                .roiPotential(calculateRoiPotential(p.getAiScore()))
                .targetMarket(p.getTargetMarket())
                .timelineMonths(p.getTimelineMonths())
                .location(p.getLocation())
                .requiredSkills(p.getRequiredSkills())
                .documentUrls(p.getDocumentUrls())
                .revisionNotes(p.getRevisionNotes())
                .milestones(milestoneDtos)
                .teamMembers(teamDtos)
                .createdAt(p.getCreatedAt())
                .build();
    }

    private String calculateRiskLevel(Integer aiScore) {
        if (aiScore == null) return "Unknown";
        if (aiScore >= 80) return "Low";
        if (aiScore >= 60) return "Medium";
        return "High";
    }

    private String calculateRoiPotential(Integer aiScore) {
        if (aiScore == null) return "Unknown";
        if (aiScore >= 85) return "Very High";
        if (aiScore >= 70) return "High";
        if (aiScore >= 50) return "Medium";
        return "Low";
    }
}
