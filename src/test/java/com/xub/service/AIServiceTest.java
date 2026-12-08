package com.xub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.AiChatResponse;
import com.xub.exception.UnauthorizedException;
import com.xub.model.AiChatMessage;
import com.xub.model.AiChatSession;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.model.enums.ChatSessionType;
import com.xub.model.enums.UserRole;
import com.xub.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AIServiceTest {

    @Mock private AiChatSessionRepository sessionRepository;
    @Mock private AiChatMessageRepository messageRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private MilestoneRepository milestoneRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private UserRepository userRepository;
    @Mock private ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private AIService aiService;

    private User ideator;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(aiService, "aiProvider", "anthropic");
        ReflectionTestUtils.setField(aiService, "anthropicApiKey", "YOUR_ANTHROPIC_API_KEY");
        ReflectionTestUtils.setField(aiService, "openaiApiKey", "YOUR_OPENAI_API_KEY");
        ideator = User.builder().id(2L).name("Priya").email("ideator@xub.com").role(UserRole.IDEATOR).build();
    }

    @Test
    void prescoreProjectProducesStructuredReportAndScore() {
        Project p = Project.builder()
                .id(1L)
                .title("Solar Cold Storage")
                .sector("CleanTech")
                .targetMarket("Rural farming cooperatives across India")
                .description("Solar-powered IoT cold storage pods reducing post-harvest crop spoilage by 45% across tier-3 agricultural hubs.")
                .fundRequired(1_500_000L)
                .requiredSkills(List.of("IoT", "React", "Python"))
                .build();

        var result = aiService.prescoreProject(p);

        assertThat(result.score()).isBetween(60, 100);
        assertThat(result.validationReportJson()).contains("market_fit");
        assertThat(result.riskLevel()).isIn("Low", "Medium", "High");
    }

    @Test
    void scorePitchRealtimeGivesActionableFeedback() {
        var weak = aiService.scorePitchRealtime("App", "", "Short idea");
        assertThat((Integer) weak.get("clarityScore")).isLessThan(60);
        assertThat((List<?>) weak.get("suggestions")).isNotEmpty();

        var strong = aiService.scorePitchRealtime(
                "AgriSense AI",
                "AgriTech",
                "An AI and IoT telemetry platform helping 10M farmers across India cut fertilizer waste by 30% in a $12B market.");
        assertThat((Integer) strong.get("clarityScore")).isGreaterThanOrEqualTo(85);
    }

    @Test
    void chatCreatesSessionAndReturnsRealSessionId() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(ideator));
        when(sessionRepository.save(any(AiChatSession.class))).thenAnswer(inv -> {
            AiChatSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(42L);
            return s;
        });
        when(messageRepository.save(any(AiChatMessage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.findRecentMessages(any(), any())).thenReturn(new java.util.ArrayList<>());

        AiChatResponse res = aiService.chat(2L, null, null, "Analyze CleanTech market", "RESEARCH", null);

        assertThat(res.getSessionId()).isEqualTo(42L);
        assertThat(res.getSessionTitle()).isEqualTo("Analyze CleanTech market");
        assertThat(res.getResponse()).contains("Research");
    }

    @Test
    void chatBlocksUnauthorizedAccessToPrivateSession() {
        User owner = User.builder().id(99L).build();
        AiChatSession privateSession = AiChatSession.builder()
                .id(77L)
                .user(owner)
                .sessionType(ChatSessionType.RESEARCH)
                .sharedWithExpert(false)
                .build();

        when(userRepository.findById(2L)).thenReturn(Optional.of(ideator));
        when(sessionRepository.findById(77L)).thenReturn(Optional.of(privateSession));

        assertThatThrownBy(() -> aiService.chat(2L, 77L, null, "Sneak peek", "RESEARCH", null))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void verifyMilestoneCompletionScoresEvidence() {
        var low = aiService.verifyMilestoneCompletion("Beta", "Desc", "done", "", 0);
        assertThat(low.confidenceScore()).isLessThan(60);

        var high = aiService.verifyMilestoneCompletion(
                "Beta",
                "Desc",
                "Deployed telemetry dashboard and completed 50 pilot sensor stress tests cleanly.",
                "https://demo.xub.in/beta",
                2);
        assertThat(high.confidenceScore()).isEqualTo(100);
    }
}

