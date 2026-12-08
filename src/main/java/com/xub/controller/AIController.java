package com.xub.controller;

import com.xub.dto.*;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.AiChatSession;
import com.xub.model.User;
import com.xub.model.enums.UserRole;
import com.xub.repository.AiChatMessageRepository;
import com.xub.repository.AiChatSessionRepository;
import com.xub.repository.UserRepository;
import com.xub.service.AIService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AIController {

    private final AIService aiService;
    private final UserRepository userRepository;
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AiChatResponse>> chat(
            Authentication auth,
            @Valid @RequestBody AiChatRequest request) {
        User user = getUser(auth);
        AiChatResponse chatResponse = aiService.chat(
                user.getId(),
                request.getSessionId(),
                request.getProjectId(),
                request.getMessage(),
                request.getSessionType(),
                request.getAttachmentContext());

        return ResponseEntity.ok(ApiResponse.success(chatResponse));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSessions(Authentication auth) {
        User user = getUser(auth);
        var sessions = sessionRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId());
        List<Map<String, Object>> sessionDtos = sessions.stream()
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s.getId());
                    m.put("title", s.getTitle() != null ? s.getTitle() : "Untitled");
                    m.put("sessionType", s.getSessionType().name());
                    m.put("sharedWithExpert", Boolean.TRUE.equals(s.getSharedWithExpert()));
                    m.put("projectId", s.getProject() != null ? s.getProject().getId() : null);
                    m.put("projectTitle", s.getProject() != null ? s.getProject().getTitle() : null);
                    m.put("projectStatus", s.getProject() != null ? s.getProject().getStatus().name() : null);
                    m.put("createdAt", s.getCreatedAt() != null ? s.getCreatedAt().toString() : null);
                    return m;
                })
                .toList();
        return ResponseEntity.ok(ApiResponse.success(sessionDtos));
    }

    @GetMapping("/sessions/{id}/messages")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSessionMessages(
            Authentication auth,
            @PathVariable Long id) {
        User user = getUser(auth);
        AiChatSession session = sessionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));

        boolean isOwner = session.getUser().getId().equals(user.getId());
        boolean isExpertShared = user.getRole() == UserRole.EXPERT && Boolean.TRUE.equals(session.getSharedWithExpert());
        if (!isOwner && !isExpertShared) {
            throw new UnauthorizedException("Access denied to this chat session");
        }

        List<Map<String, Object>> messages = messageRepository.findBySession_IdOrderByCreatedAtAsc(id).stream()
                .map(msg -> Map.<String, Object>of(
                        "id", msg.getId(),
                        "role", msg.getRole().name().toLowerCase(),
                        "content", msg.getContent(),
                        "createdAt", msg.getCreatedAt() != null ? msg.getCreatedAt().toString() : ""))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(messages));
    }

    @PostMapping("/session/share")
    public ResponseEntity<ApiResponse<String>> shareSession(
            Authentication auth,
            @RequestParam Long sessionId) {
        User user = getUser(auth);
        AiChatSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!session.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedException("You can only share your own chat sessions");
        }
        session.setSharedWithExpert(true);
        sessionRepository.save(session);
        return ResponseEntity.ok(ApiResponse.success("Session shared with expert", null));
    }

    @PostMapping("/prescore-pitch")
    public ResponseEntity<ApiResponse<Map<String, Object>>> prescorePitch(
            @RequestBody Map<String, String> payload) {
        return ResponseEntity.ok(ApiResponse.success(aiService.scorePitchRealtime(
                payload.getOrDefault("title", ""),
                payload.getOrDefault("sector", ""),
                payload.getOrDefault("description", ""))));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
