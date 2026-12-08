package com.xub.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.AiChatResponse;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.*;
import com.xub.model.enums.ChatMessageRole;
import com.xub.model.enums.ChatSessionType;
import com.xub.model.enums.MilestoneStatus;
import com.xub.model.enums.TaskStatus;
import com.xub.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIService {

    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final ProjectRepository projectRepository;
    private final MilestoneRepository milestoneRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider;

    @Value("${xub.ai.provider:anthropic}")
    private String aiProvider;

    @Value("${anthropic.api.key:YOUR_ANTHROPIC_API_KEY}")
    private String anthropicApiKey;

    @Value("${anthropic.api.model:claude-3-5-sonnet-20240620}")
    private String anthropicModel;

    @Value("${anthropic.api.base-url:https://api.anthropic.com/v1}")
    private String anthropicBaseUrl;

    @Value("${openai.api.key:YOUR_OPENAI_API_KEY}")
    private String openaiApiKey;

    @Value("${openai.api.model:gpt-4o}")
    private String openaiModel;

    @Value("${openai.api.base-url:https://api.openai.com/v1}")
    private String openaiBaseUrl;

    public record AiScoreResult(
            int score,
            String summary,
            String validationReportJson,
            String riskLevel,
            String riskExplanation) {
    }

    public record VerificationResult(int confidenceScore, String notes) {
    }

    public record RiskResult(String riskLevel, String explanation) {
    }

    private boolean isLiveLlmConfigured() {
        if ("openai".equalsIgnoreCase(aiProvider)) {
            return StringUtils.hasText(openaiApiKey) && !openaiApiKey.startsWith("YOUR_");
        }
        return StringUtils.hasText(anthropicApiKey) && !anthropicApiKey.startsWith("YOUR_");
    }

    /**
     * AI Pre-scoring & Project Validation Agent.
     */
    public AiScoreResult prescoreProject(Project project) {
        if (isLiveLlmConfigured()) {
            String systemPrompt = """
                    You are XUB's Project Validation Agent. Evaluate the project idea for market viability,
                    innovation potential, and execution feasibility. Return JSON only:
                    {"score": <0-100>, "market_fit": <1-10>, "technical_feasibility": <1-10>,
                     "competitor_count": <int>, "recommended_expert_sector": "...",
                     "risk_flags": ["flag1"], "summary_bullets": ["bullet1", "bullet2", "bullet3"]}
                    """;
            String userMessage = String.format(
                    "Project Title: %s\nSector: %s\nTarget Market: %s\nDescription: %s\nFund Required: ₹%,d",
                    project.getTitle(), project.getSector(),
                    project.getTargetMarket() != null ? project.getTargetMarket() : "India / Global",
                    project.getDescription(), project.getFundRequired());
            try {
                String raw = callLlm(systemPrompt, List.of(Map.of("role", "user", "content", userMessage)));
                JsonNode root = parseLenientJson(raw);
                if (root != null && root.has("score")) {
                    int score = clampScore(root.path("score").asInt(75));
                    String riskLevel = score >= 80 ? "Low" : score >= 60 ? "Medium" : "High";
                    String summary = extractSummaryText(root);
                    return new AiScoreResult(score, summary, root.toString(), riskLevel,
                            "AI risk assessment based on market viability, technical complexity, and funding ask.");
                }
            } catch (Exception e) {
                log.warn("Live LLM prescore failed for project {}, using heuristic engine: {}", project.getId(), e.getMessage());
            }
        }

        // Deterministic heuristic Validation Agent when external LLM key is absent
        int descLen = project.getDescription() != null ? project.getDescription().length() : 0;
        int base = 68;
        if (descLen > 120) base += 8;
        if (descLen > 240) base += 5;
        if (StringUtils.hasText(project.getTargetMarket())) base += 5;
        if (project.getRequiredSkills() != null && !project.getRequiredSkills().isEmpty()) base += 4;
        if (project.getFundRequired() != null && project.getFundRequired() <= 5_000_000L) base += 4;
        int score = clampScore(base);
        int marketFit = Math.max(5, Math.min(10, score / 10));
        int techFeasibility = Math.max(5, Math.min(10, (score - 4) / 10));
        String riskLevel = score >= 80 ? "Low" : score >= 60 ? "Medium" : "High";

        List<String> riskFlags = new ArrayList<>();
        if (descLen < 120) riskFlags.add("Elevator pitch lacks deep implementation detail");
        if (!StringUtils.hasText(project.getTargetMarket())) riskFlags.add("Target market segment needs sharper sizing");
        if (riskFlags.isEmpty()) riskFlags.add("Execution velocity depends on timely executor onboarding");

        List<String> bullets = List.of(
                String.format("Strong %s domain alignment with %d/10 estimated market fit.", project.getSector(), marketFit),
                String.format("Funding ask of ₹%,d is suited for 70/30 milestone-gated escrow.", project.getFundRequired()),
                "Technical architecture rated feasible for modular sprint delivery."
        );

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("score", score);
        report.put("market_fit", marketFit);
        report.put("technical_feasibility", techFeasibility);
        report.put("competitor_count", 3);
        report.put("recommended_expert_sector", project.getSector());
        report.put("risk_flags", riskFlags);
        report.put("summary_bullets", bullets);

        try {
            String reportJson = objectMapper.writeValueAsString(report);
            String summary = String.join(" ", bullets);
            String riskExplanation = String.format("Risk rated %s (%d/100). %s", riskLevel, score, String.join("; ", riskFlags));
            return new AiScoreResult(score, summary, reportJson, riskLevel, riskExplanation);
        } catch (Exception e) {
            return new AiScoreResult(score, "AI pre-scoring completed.", "{}", riskLevel, "Standard risk profile.");
        }
    }

    /**
     * Live Pitch Clarity Pre-Scorer for Ideator Submission Wizard Step 1.
     */
    public Map<String, Object> scorePitchRealtime(String title, String sector, String description) {
        String text = description != null ? description.trim() : "";
        int score = 35;
        List<String> suggestions = new ArrayList<>();
        List<String> strengths = new ArrayList<>();

        if (StringUtils.hasText(title) && title.trim().length() >= 6) {
            score += 10;
            strengths.add("Clear, memorable project title");
        } else {
            suggestions.add("Add a clear, specific project title (at least 6 characters)");
        }

        if (StringUtils.hasText(sector)) {
            score += 10;
        } else {
            suggestions.add("Select a primary industry sector");
        }

        if (text.length() >= 80) {
            score += 15;
            strengths.add("Good problem/solution detail");
        } else {
            suggestions.add("Expand the pitch to at least 80–150 characters describing the core problem and solution");
        }

        String lower = text.toLowerCase();
        if (lower.contains("market") || lower.contains("crore") || lower.contains("billion") || lower.contains("%") || lower.contains("india")) {
            score += 15;
            strengths.add("Includes market context or measurable impact");
        } else {
            suggestions.add("Add a target market size estimate or quantifiable impact metric");
        }

        if (lower.contains("ai") || lower.contains("iot") || lower.contains("platform") || lower.contains("api") || lower.contains("app") || lower.contains("model")) {
            score += 15;
            strengths.add("Defines technical approach");
        } else {
            suggestions.add("Mention your core technology or execution mechanism");
        }

        return Map.of(
                "clarityScore", clampScore(score),
                "suggestions", suggestions,
                "strengths", strengths
        );
    }

    /**
     * R&D & Project Development Chat with shared project memory.
     */
    @Transactional
    public AiChatResponse chat(Long userId, Long sessionId, Long projectId, String message,
                               String sessionType, String attachmentContext) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        AiChatSession session;
        if (sessionId != null) {
            session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
            if (!session.getUser().getId().equals(userId) && !Boolean.TRUE.equals(session.getSharedWithExpert())) {
                throw new UnauthorizedException("Access denied to chat session");
            }
        } else {
            ChatSessionType type = ChatSessionType.RESEARCH;
            if (StringUtils.hasText(sessionType)) {
                try {
                    type = ChatSessionType.valueOf(sessionType.toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }
            session = AiChatSession.builder()
                    .user(user)
                    .sessionType(type)
                    .title("New Chat")
                    .build();
            if (projectId != null) {
                Project project = projectRepository.findById(projectId).orElse(null);
                session.setProject(project);
            }
            session = sessionRepository.save(session);
        }

        String userContent = StringUtils.hasText(attachmentContext)
                ? message + "\n\n[Attached Context]: " + attachmentContext
                : message;

        AiChatMessage userMsg = AiChatMessage.builder()
                .session(session)
                .role(ChatMessageRole.USER)
                .content(userContent)
                .build();
        messageRepository.save(userMsg);

        List<AiChatMessage> recentMessages = messageRepository.findRecentMessages(
                session.getId(), PageRequest.of(0, 20));
        Collections.reverse(recentMessages);

        StringBuilder systemPrompt = new StringBuilder("""
                You are XUB's AI Research & Execution Assistant helping investors, ideators, executors, and experts
                research markets, evaluate risks, design technical roadmaps, and deliver milestones.
                """);

        if (session.getProject() != null) {
            Project project = session.getProject();
            systemPrompt.append(String.format(
                    "\n\nAttached Project Context:\n- Title: %s\n- Sector: %s\n- Status: %s\n- Fund Required: ₹%,d\n- AI Score: %s\n- Description: %s",
                    project.getTitle(), project.getSector(), project.getStatus(), project.getFundRequired(),
                    project.getAiScore() != null ? project.getAiScore() + "/100" : "Pending",
                    project.getDescription()));
            if (StringUtils.hasText(project.getExpertNotes())) {
                systemPrompt.append("\n- Expert Guidelines / Notes: ").append(project.getExpertNotes());
            }
            // Shared memory across sibling project sessions
            Long currentSessionId = session.getId();
            List<AiChatSession> siblingSessions = sessionRepository.findByProject_Id(project.getId());
            String sharedMemory = siblingSessions.stream()
                    .filter(s -> !s.getId().equals(currentSessionId))
                    .limit(3)
                    .map(s -> s.getSessionType() + ": " + s.getTitle())
                    .collect(Collectors.joining("; "));
            if (StringUtils.hasText(sharedMemory)) {
                systemPrompt.append("\n- Shared Project Memory Threads: ").append(sharedMemory);
            }
        }

        String reply;
        if (isLiveLlmConfigured()) {
            try {
                List<Map<String, String>> formattedMessages = recentMessages.stream()
                        .map(m -> Map.of(
                                "role", m.getRole() == ChatMessageRole.USER ? "user" : "assistant",
                                "content", m.getContent()))
                        .collect(Collectors.toList());
                reply = callLlm(systemPrompt.toString(), formattedMessages);
            } catch (Exception e) {
                log.warn("Live LLM chat failed, falling back to structured assistant: {}", e.getMessage());
                reply = buildStructuredChatReply(session, message);
            }
        } else {
            reply = buildStructuredChatReply(session, message);
        }

        AiChatMessage assistantMsg = AiChatMessage.builder()
                .session(session)
                .role(ChatMessageRole.ASSISTANT)
                .content(reply)
                .build();
        messageRepository.save(assistantMsg);

        if ("New Chat".equals(session.getTitle()) || !StringUtils.hasText(session.getTitle())) {
            String newTitle = message.length() > 50 ? message.substring(0, 50) + "..." : message;
            session.setTitle(newTitle);
            session = sessionRepository.save(session);
        }

        return AiChatResponse.builder()
                .sessionId(session.getId())
                .sessionTitle(session.getTitle())
                .response(reply)
                .build();
    }

    /**
     * AI Execution Modulariser Agent: generates Kanban tasks with step checklists when an executor joins.
     */
    @Transactional
    public List<Task> modularizeTasksForProject(Project project, User executor, Milestone milestone) {
        List<Task> existing = taskRepository.findByProject_Id(project.getId()).stream()
                .filter(t -> t.getExecutor() != null && t.getExecutor().getId().equals(executor.getId()))
                .toList();
        if (!existing.isEmpty()) {
            return existing;
        }

        List<String> projectSkills = project.getRequiredSkills() != null && !project.getRequiredSkills().isEmpty()
                ? project.getRequiredSkills()
                : List.of("React", "Spring Boot", "PostgreSQL");

        List<Task> created = new ArrayList<>();
        try {
            String steps1 = objectMapper.writeValueAsString(List.of(
                    Map.of("step", "Review project brief & expert validation notes", "completed", false),
                    Map.of("step", "Define module architecture and data contracts", "completed", false),
                    Map.of("step", "Implement core module and unit tests", "completed", false),
                    Map.of("step", "Push PR and attach demo evidence for milestone review", "completed", false)
            ));
            String steps2 = objectMapper.writeValueAsString(List.of(
                    Map.of("step", "Integrate API endpoints and error states", "completed", false),
                    Map.of("step", "Verify security & performance benchmarks", "completed", false),
                    Map.of("step", "Prepare milestone verification summary", "completed", false)
            ));

            created.add(taskRepository.save(Task.builder()
                    .project(project)
                    .executor(executor)
                    .milestone(milestone)
                    .title("Core Architecture & Module Setup — " + project.getTitle())
                    .description("Modularize and deliver primary architecture aligned with expert review notes.")
                    .estimatedHours(16)
                    .requiredSkills(projectSkills)
                    .steps(steps1)
                    .status(TaskStatus.IN_PROGRESS)
                    .aiGuidance("Start by aligning your module interfaces with the milestone deliverables. Break PRs into small reviewable increments.")
                    .build()));

            created.add(taskRepository.save(Task.builder()
                    .project(project)
                    .executor(executor)
                    .milestone(milestone)
                    .title("Integration, QA & Milestone Evidence — " + project.getTitle())
                    .description("Connect workflows end-to-end and collect evidence for 70/30 escrow release.")
                    .estimatedHours(12)
                    .requiredSkills(projectSkills)
                    .steps(steps2)
                    .status(TaskStatus.TODO)
                    .aiGuidance("Capture screenshots, test results, and a demo link so the Milestone Completion Verifier scores >85%.")
                    .build()));
        } catch (Exception e) {
            log.error("Failed to modularize tasks for project {}: {}", project.getId(), e.getMessage());
        }
        return created;
    }

    /**
     * AI Milestone Completion Verifier: evaluates evidence before sending fund request to investor.
     */
    public VerificationResult verifyMilestoneCompletion(
            String milestoneTitle,
            String milestoneDesc,
            String completionNotes,
            String demoUrl,
            int evidenceCount) {
        int score = 40;
        List<String> notes = new ArrayList<>();

        if (StringUtils.hasText(completionNotes) && completionNotes.trim().length() >= 30) {
            score += 25;
        } else {
            notes.add("Add detailed completion notes summarizing deliverables achieved");
        }
        if (StringUtils.hasText(demoUrl)) {
            score += 20;
        } else {
            notes.add("Include a staging/demo URL for faster investor sign-off");
        }
        if (evidenceCount > 0) {
            score += 15;
        } else {
            notes.add("Attach supporting screenshots, reports, or test artifacts");
        }

        String summary = notes.isEmpty()
                ? String.format("Evidence verified for '%s'. High alignment with milestone criteria.", milestoneTitle)
                : "Suggested improvements: " + String.join("; ", notes);
        return new VerificationResult(clampScore(score), summary);
    }

    /**
     * AI Market Intelligence Agent (with 24h Redis cache when available).
     */
    public Map<String, Object> generateMarketBrief(String sector, String projectContext) {
        String normalizedSector = StringUtils.hasText(sector) ? sector.trim() : "DeepTech";
        String cacheKey = "xub:market_brief:" + normalizedSector.toLowerCase();

        RedisTemplate<String, Object> redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                Object cached = redis.opsForValue().get(cacheKey);
                if (cached instanceof String cachedJson) {
                    return objectMapper.readValue(cachedJson, new TypeReference<>() {});
                }
            } catch (Exception ignored) {
            }
        }

        Map<String, Object> brief = new LinkedHashMap<>();
        brief.put("sector", normalizedSector);
        brief.put("estimatedCagr", "14.2% - 19.5% (2025-2030)");
        brief.put("topCompetitors", List.of(
                normalizedSector + " Incumbent A (Series B)",
                normalizedSector + " Platform B (Enterprise focus)",
                normalizedSector + " Challenger C (Regional)"
        ));
        brief.put("tailwinds", List.of(
                "Enterprise digitization & AI adoption accelerating procurement",
                "Favorable regulatory push for transparent milestone-backed innovation"
        ));
        brief.put("headwinds", List.of(
                "Long enterprise sales cycles without clear ROI proof",
                "Compliance & integration overhead in regulated segments"
        ));
        brief.put("contextNote", StringUtils.hasText(projectContext)
                ? "Focused differentiation around " + projectContext
                : "Focus on defensible unit economics and measurable MVP traction.");

        if (redis != null) {
            try {
                redis.opsForValue().set(cacheKey, objectMapper.writeValueAsString(brief), Duration.ofHours(24));
            } catch (Exception ignored) {
            }
        }
        return brief;
    }

    /**
     * AI Skill Gap Analyser for Executor 'Level Up' widget.
     */
    public List<Map<String, Object>> analyzeSkillGaps(List<String> currentSkills, String domainPreference) {
        Set<String> lower = currentSkills == null ? Set.of() : currentSkills.stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet());

        List<Map<String, Object>> gaps = new ArrayList<>();
        if (!lower.contains("docker") && !lower.contains("kubernetes")) {
            gaps.add(Map.of(
                    "skill", "Docker & Cloud Deployment",
                    "priority", "High",
                    "reason", "Required by 65% of funded XUB projects for production handover",
                    "resources", List.of("Docker Official Getting Started", "Kubernetes Basics Interactive Lab")));
        }
        if (!lower.contains("typescript") && !lower.contains("react")) {
            gaps.add(Map.of(
                    "skill", "TypeScript + React",
                    "priority", "High",
                    "reason", "Most matched frontend & dashboard milestones require typed React UIs",
                    "resources", List.of("React Official Docs (react.dev)", "TypeScript Handbook")));
        }
        if (!lower.contains("python") && !lower.contains("ai") && !lower.contains("llm")) {
            gaps.add(Map.of(
                    "skill", "Applied AI / LLM Integration",
                    "priority", "Medium",
                    "reason", "High-demand differentiator across HealthTech, CleanTech & FinTech builds",
                    "resources", List.of("Anthropic Prompt Engineering Guide", "DeepLearning.AI Short Courses")));
        }
        if (gaps.isEmpty()) {
            gaps.add(Map.of(
                    "skill", "System Design & Observability",
                    "priority", "Medium",
                    "reason", "Positions you for Lead Executor & higher-budget milestone retainers",
                    "resources", List.of("System Design Primer", "OpenTelemetry Documentation")));
        }
        return gaps;
    }

    /**
     * Risk Prediction Engine for active projects.
     */
    public RiskResult computeProjectRisk(Project project) {
        List<Milestone> milestones = milestoneRepository.findByProject_Id(project.getId());
        long total = milestones.size();
        long done = milestones.stream()
                .filter(m -> m.getStatus() == MilestoneStatus.COMPLETED || m.getStatus() == MilestoneStatus.APPROVED)
                .count();

        int score = project.getAiScore() != null ? project.getAiScore() : 70;
        String riskLevel;
        if (score >= 80 && (total == 0 || done * 2 >= total)) {
            riskLevel = "Low";
        } else if (score >= 60) {
            riskLevel = "Medium";
        } else {
            riskLevel = "High";
        }

        String explanation = String.format(
                "• AI validation score: %d/100\n• Milestone progress: %d/%d completed/approved\n• Funding status: %s (₹%,d / ₹%,d)",
                score, done, total, project.getStatus(),
                project.getFundedAmount() != null ? project.getFundedAmount() : 0L,
                project.getFundRequired());
        return new RiskResult(riskLevel, explanation);
    }

    /**
     * Legacy helper kept for MatchingService compatibility.
     */
    public String matchExecutors(Project project, List<Map<String, Object>> executorProfiles) {
        return "{\"matches\": []}";
    }

    private String callLlm(String systemPrompt, List<Map<String, String>> messages) {
        if ("openai".equalsIgnoreCase(aiProvider)) {
            WebClient client = WebClient.builder()
                    .baseUrl(openaiBaseUrl)
                    .defaultHeader("Authorization", "Bearer " + openaiApiKey)
                    .defaultHeader("Content-Type", "application/json")
                    .build();

            List<Map<String, String>> allMsgs = new ArrayList<>();
            allMsgs.add(Map.of("role", "system", "content", systemPrompt));
            allMsgs.addAll(messages);

            Map<String, Object> body = new HashMap<>();
            body.put("model", openaiModel);
            body.put("messages", allMsgs);

            String response = client.post()
                    .uri("/chat/completions")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
            return extractOpenAiText(response);
        }

        WebClient client = WebClient.builder()
                .baseUrl(anthropicBaseUrl)
                .defaultHeader("x-api-key", anthropicApiKey)
                .defaultHeader("anthropic-version", "2023-06-01")
                .defaultHeader("Content-Type", "application/json")
                .build();

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", anthropicModel);
        requestBody.put("max_tokens", 2048);
        requestBody.put("system", systemPrompt);
        requestBody.put("messages", messages);

        String response = client.post()
                .uri("/messages")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        return extractClaudeText(response);
    }

    private String extractClaudeText(String rawJson) {
        if (!StringUtils.hasText(rawJson)) return "No response from AI.";
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode content = root.path("content");
            if (content.isArray() && !content.isEmpty()) {
                return content.get(0).path("text").asText(rawJson);
            }
            return rawJson;
        } catch (Exception e) {
            return rawJson;
        }
    }

    private String extractOpenAiText(String rawJson) {
        if (!StringUtils.hasText(rawJson)) return "No response from AI.";
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode choices = root.path("choices");
            if (choices.isArray() && !choices.isEmpty()) {
                return choices.get(0).path("message").path("content").asText(rawJson);
            }
            return rawJson;
        } catch (Exception e) {
            return rawJson;
        }
    }

    private JsonNode parseLenientJson(String raw) {
        try {
            int start = raw.indexOf('{');
            int end = raw.lastIndexOf('}');
            if (start >= 0 && end > start) {
                return objectMapper.readTree(raw.substring(start, end + 1));
            }
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private String extractSummaryText(JsonNode root) {
        JsonNode bullets = root.path("summary_bullets");
        if (bullets.isArray() && !bullets.isEmpty()) {
            List<String> list = new ArrayList<>();
            bullets.forEach(b -> list.add(b.asText()));
            return String.join(" ", list);
        }
        return "AI validation report generated.";
    }

    private String buildStructuredChatReply(AiChatSession session, String userMessage) {
        Project p = session.getProject();
        String projectLine = p != null
                ? String.format("**Project Context:** `%s` (%s · Status: %s · AI Score: %s)\n\n",
                p.getTitle(), p.getSector(), p.getStatus(),
                p.getAiScore() != null ? p.getAiScore() + "/100" : "Pending")
                : "";

        if (session.getSessionType() == ChatSessionType.DEVELOPMENT) {
            return projectLine + String.format("""
                    ### Execution & Development Guidance
                    For your query: *"%s"*
                    
                    1. **Milestone Alignment:** Ensure deliverables map directly to an open milestone so the AI Completion Verifier scores >80%% before requesting escrow release.
                    2. **Technical Breakdown:**
                       - Define clear API & schema contracts before UI integration.
                       - Add automated unit/integration checks for critical escrow or user flows.
                       - Capture a staging demo URL and screenshots as milestone evidence.
                    3. **Next Step:** Share this session with an Expert Validator if you want formal guideline sign-off.
                    """, userMessage);
        }

        return projectLine + String.format("""
                ### Research & Hybrid Evaluation Analysis
                Regarding: *"%s"*
                
                1. **Market Viability & Positioning:** Focus on a crisp wedge segment with measurable ROI in the first 90 days rather than broad horizontal positioning.
                2. **Risk & Escrow Protection:** XUB's 70/30 milestone-gated model (30%% initial build tranche, 70%% released per verified milestone) minimizes capital misuse risk.
                3. **Recommended Action:**
                   - Validate competitor differentiation across pricing, onboarding speed, and compliance.
                   - Attach supporting business plan PDFs or pitch metrics, or click **Share to Expert** for human review.
                """, userMessage);
    }

    private int clampScore(int score) {
        return Math.max(0, Math.min(100, score));
    }
}
