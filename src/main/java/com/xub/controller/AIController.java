package com.xub.controller;

import com.xub.dto.*;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.AIService;
import com.xub.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import com.xub.repository.AiChatSessionRepository;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AIController {

        private final AIService aiService;
        private final UserRepository userRepository;
        private final AiChatSessionRepository sessionRepository;

        @PostMapping("/chat")
        public ResponseEntity<ApiResponse<AiChatResponse>> chat(
                        Authentication auth,
                        @Valid @RequestBody AiChatRequest request) {
                User user = getUser(auth);
                String response = aiService.chat(
                                user.getId(),
                                request.getSessionId(),
                                request.getProjectId(),
                                request.getMessage(),
                                request.getSessionType());

                AiChatResponse chatResponse = AiChatResponse.builder()
                                .sessionId(request.getSessionId())
                                .response(response)
                                .build();

                return ResponseEntity.ok(ApiResponse.success(chatResponse));
        }

        @GetMapping("/sessions")
        public ResponseEntity<ApiResponse<List<Object>>> getSessions(Authentication auth) {
                User user = getUser(auth);
                var sessions = sessionRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId());
                List<Object> sessionDtos = sessions.stream()
                                .map(s -> java.util.Map.of(
                                                "id", s.getId(),
                                                "title", s.getTitle() != null ? s.getTitle() : "Untitled",
                                                "sessionType", s.getSessionType().name(),
                                                "sharedWithExpert", s.getSharedWithExpert(),
                                                "createdAt", s.getCreatedAt().toString()))
                                .collect(java.util.stream.Collectors.toList());
                return ResponseEntity.ok(ApiResponse.success(sessionDtos));
        }

        @PostMapping("/session/share")
        public ResponseEntity<ApiResponse<String>> shareSession(@RequestParam Long sessionId) {
                var session = sessionRepository.findById(sessionId)
                                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
                session.setSharedWithExpert(true);
                sessionRepository.save(session);
                return ResponseEntity.ok(ApiResponse.success("Session shared with expert", null));
        }

        private User getUser(Authentication auth) {
                return userRepository.findByEmail(auth.getName())
                                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        }
}
