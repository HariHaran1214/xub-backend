package com.xub.service;

import com.xub.dto.ReviewSubmitRequest;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.*;
import com.xub.model.enums.*;
import com.xub.repository.*;
import com.xub.controller.ExecutorController;
import com.xub.controller.ExpertController;
import com.xub.controller.NotificationController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowControllersTest {

    @Mock private UserRepository userRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectTeamRepository projectTeamRepository;
    @Mock private EarningRepository earningRepository;
    @Mock private ExecutorProfileRepository executorProfileRepository;
    @Mock private PayoutRequestRepository payoutRequestRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private MilestoneRepository milestoneRepository;
    @Mock private ExpertProfileRepository expertProfileRepository;
    @Mock private AiChatSessionRepository aiChatSessionRepository;
    @Mock private AIService aiService;
    @Mock private PaymentService paymentService;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private ExecutorController executorController;
    @InjectMocks private ExpertController expertController;

    @Test
    void completeTaskStepPersistsStepAndMarksTaskCompleted() {
        User exec = User.builder().id(3L).email("executor@xub.com").role(UserRole.EXECUTOR).build();
        Project proj = Project.builder().id(1L).title("Agri AI").build();
        Task task = Task.builder()
                .id(10L)
                .project(proj)
                .executor(exec)
                .title("Build UI")
                .steps("[{\"step\":\"Step 1\",\"completed\":true},{\"step\":\"Step 2\",\"completed\":false}]")
                .status(TaskStatus.IN_PROGRESS)
                .build();

        when(userRepository.findByEmail("executor@xub.com")).thenReturn(Optional.of(exec));
        when(taskRepository.findById(10L)).thenReturn(Optional.of(task));
        when(aiService.computeProjectRisk(proj)).thenReturn(new AIService.RiskResult("Low", "Good"));
        when(taskRepository.save(any(Task.class))).thenAnswer(i -> i.getArgument(0));

        Authentication auth = new UsernamePasswordAuthenticationToken("executor@xub.com", null);
        var res = executorController.completeTaskStep(auth, 10L, 1, true);

        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().getData().getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(task.getSteps()).contains("\"completed\":true");
    }

    @Test
    void expertRevisionVerdictSetsRevisionRequestedAndCreditsFee() {
        User expert = User.builder().id(4L).name("Dr. Sunita").email("expert@xub.com").role(UserRole.EXPERT).build();
        User ideator = User.builder().id(2L).name("Priya").build();
        Project proj = Project.builder().id(5L).ideator(ideator).title("Grid AI").status(ProjectStatus.UNDER_REVIEW).build();
        ExpertProfile expProfile = ExpertProfile.builder().id(1L).user(expert).totalReviews(10).build();

        when(userRepository.findByEmail("expert@xub.com")).thenReturn(Optional.of(expert));
        when(projectRepository.findById(5L)).thenReturn(Optional.of(proj));
        when(expertProfileRepository.findByUser_Id(4L)).thenReturn(Optional.of(expProfile));

        ReviewSubmitRequest req = new ReviewSubmitRequest();
        req.setProjectId(5L);
        req.setOverallScore(62);
        req.setMarketFitScore(7);
        req.setTechnicalFeasibilityScore(6);
        req.setVerdict("REQUEST_REVISION");
        req.setRecommendation("Provide unit economics model");
        req.setApproved(false);

        Authentication auth = new UsernamePasswordAuthenticationToken("expert@xub.com", null);
        var res = expertController.submitReview(auth, req);

        assertThat(res.getBody().isSuccess()).isTrue();
        assertThat(proj.getStatus()).isEqualTo(ProjectStatus.REVISION_REQUESTED);
        assertThat(expProfile.getTotalReviews()).isEqualTo(11);
        verify(earningRepository).save(any(Earning.class));
    }
}

