package com.xub.service;

import com.xub.model.AiChatMessage;
import com.xub.model.AiChatSession;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.model.enums.ChatMessageRole;
import com.xub.model.enums.ChatSessionType;
import com.xub.repository.AiChatMessageRepository;
import com.xub.repository.AiChatSessionRepository;
import com.xub.repository.ProjectRepository;
import com.xub.repository.UserRepository;
import com.xub.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIService {

    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;

    @Value("${anthropic.api.key}")
    private String apiKey;

    @Value("${anthropic.api.model}")
    private String model;

    @Value("${anthropic.api.base-url}")
    private String baseUrl;

    public record AiScoreResult(int score, String summary) {
    }

    /**
     * AI Pre-scoring: evaluate a project idea and return a score with summary.
     */
    public AiScoreResult prescoreProject(Project project) {
        String systemPrompt = """
                You are XUB's project evaluation AI. Score this project idea for market viability,
                innovation potential, and execution feasibility. Return JSON only:
                {"score": <0-100>, "market_viability": <0-100>, "innovation": <0-100>,
                 "feasibility": <0-100>, "summary_bullets": ["bullet1", "bullet2", ...]}
                """;

        String userMessage = String.format(
                "Project Title: %s\nSector: %s\nDescription: %s\nFund Required: ₹%,d",
                project.getTitle(), project.getSector(), project.getDescription(),
                project.getFundRequired() / 100);

        try {
            String response = callClaude(systemPrompt, userMessage);
            // Parse the AI score from response (simplified — in production use Jackson)
            int score = extractScore(response);
            return new AiScoreResult(score, response);
        } catch (Exception e) {
            log.error("AI pre-scoring failed for project {}: {}", project.getId(), e.getMessage());
            return new AiScoreResult(70, "AI scoring temporarily unavailable. Manual review required.");
        }
    }

    /**
     * R&D Chat: handle a chat message in an AI session.
     */
    @Transactional
    public String chat(Long userId, Long sessionId, Long projectId, String message, String sessionType) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        AiChatSession session;
        if (sessionId != null) {
            session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        } else {
            session = AiChatSession.builder()
                    .user(user)
                    .sessionType(sessionType != null ? ChatSessionType.valueOf(sessionType) : ChatSessionType.RESEARCH)
                    .title("New Chat")
                    .build();
            if (projectId != null) {
                Project project = projectRepository.findById(projectId).orElse(null);
                session.setProject(project);
            }
            session = sessionRepository.save(session);
        }

        // Save user message
        AiChatMessage userMsg = AiChatMessage.builder()
                .session(session)
                .role(ChatMessageRole.USER)
                .content(message)
                .build();
        messageRepository.save(userMsg);

        // Get last 20 messages for context
        List<AiChatMessage> recentMessages = messageRepository.findRecentMessages(
                session.getId(), PageRequest.of(0, 20));
        Collections.reverse(recentMessages);

        String systemPrompt = """
                You are XUB's AI research assistant helping innovators develop and validate their project ideas.
                You have context about the user's project. Help with research, market analysis, competitive
                landscape, and development planning. Be thorough and actionable.
                """;

        if (session.getProject() != null) {
            Project project = session.getProject();
            systemPrompt += String.format("\n\nProject context - Title: %s, Sector: %s, Description: %s",
                    project.getTitle(), project.getSector(), project.getDescription());
        }

        try {
            String response = callClaudeWithHistory(systemPrompt, recentMessages);

            // Save assistant response
            AiChatMessage assistantMsg = AiChatMessage.builder()
                    .session(session)
                    .role(ChatMessageRole.ASSISTANT)
                    .content(response)
                    .build();
            messageRepository.save(assistantMsg);

            // Update session title from first message
            if (session.getTitle().equals("New Chat")) {
                session.setTitle(message.length() > 50 ? message.substring(0, 50) + "..." : message);
                sessionRepository.save(session);
            }

            return response;
        } catch (Exception e) {
            log.error("AI chat failed: {}", e.getMessage());
            return "I'm experiencing connectivity issues. Please try again in a moment.";
        }
    }

    /**
     * Executor Matching: rank executors for a project.
     */
    public String matchExecutors(Project project, List<Map<String, Object>> executorProfiles) {
        String systemPrompt = """
                You are XUB's AI matching engine. Given a project's requirements and available executor profiles,
                rank and suggest the best matches. Return JSON:
                {"matches": [{"executor_id": <id>, "match_score": <0-100>, "reasoning": "..."}]}
                """;

        String userMessage = String.format(
                "Project: %s\nSector: %s\nDescription: %s\n\nAvailable Executors:\n%s",
                project.getTitle(), project.getSector(), project.getDescription(),
                executorProfiles.toString());

        try {
            return callClaude(systemPrompt, userMessage);
        } catch (Exception e) {
            log.error("Executor matching failed: {}", e.getMessage());
            return "{\"matches\": []}";
        }
    }

    /**
     * Task Modularization: break milestone into step-by-step tasks.
     */
    public String modularizeTasks(String milestoneTitle, String milestoneDescription, String projectContext) {
        String systemPrompt = """
                You are XUB's AI task modularization engine. Break down a project milestone into step-by-step
                tasks with guidance for executors. Return JSON:
                {"tasks": [{"title": "...", "steps": ["step1", "step2"], "ai_guidance": "...", "estimated_hours": <n>}]}
                """;

        String userMessage = String.format(
                "Milestone: %s\nDescription: %s\nProject Context: %s",
                milestoneTitle, milestoneDescription, projectContext);

        try {
            return callClaude(systemPrompt, userMessage);
        } catch (Exception e) {
            log.error("Task modularization failed: {}", e.getMessage());
            return "{\"tasks\": []}";
        }
    }

    private String callClaude(String systemPrompt, String userMessage) {
        WebClient client = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-api-key", apiKey)
                .defaultHeader("anthropic-version", "2023-06-01")
                .defaultHeader("Content-Type", "application/json")
                .build();

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("max_tokens", 4096);
        requestBody.put("system", systemPrompt);
        requestBody.put("messages", List.of(
                Map.of("role", "user", "content", userMessage)));

        String response = client.post()
                .uri("/messages")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        return extractContent(response);
    }

    private String callClaudeWithHistory(String systemPrompt, List<AiChatMessage> messages) {
        WebClient client = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-api-key", apiKey)
                .defaultHeader("anthropic-version", "2023-06-01")
                .defaultHeader("Content-Type", "application/json")
                .build();

        List<Map<String, String>> formattedMessages = messages.stream()
                .map(m -> Map.of(
                        "role", m.getRole() == ChatMessageRole.USER ? "user" : "assistant",
                        "content", m.getContent()))
                .collect(Collectors.toList());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("max_tokens", 4096);
        requestBody.put("system", systemPrompt);
        requestBody.put("messages", formattedMessages);

        String response = client.post()
                .uri("/messages")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        return extractContent(response);
    }

    private String extractContent(String response) {
        // Simple extraction — in production use Jackson ObjectMapper
        if (response == null)
            return "No response from AI";
        int textStart = response.indexOf("\"text\":\"");
        if (textStart == -1)
            return response;
        int contentStart = textStart + 8;
        int contentEnd = response.indexOf("\"", contentStart);
        if (contentEnd == -1)
            return response;
        return response.substring(contentStart, contentEnd)
                .replace("\\n", "\n")
                .replace("\\\"", "\"");
    }

    private int extractScore(String response) {
        try {
            int scoreStart = response.indexOf("\"score\":");
            if (scoreStart == -1)
                return 70;
            String afterScore = response.substring(scoreStart + 8).trim();
            StringBuilder digits = new StringBuilder();
            for (char c : afterScore.toCharArray()) {
                if (Character.isDigit(c))
                    digits.append(c);
                else if (!digits.isEmpty())
                    break;
            }
            return Integer.parseInt(digits.toString());
        } catch (Exception e) {
            return 70;
        }
    }
}
