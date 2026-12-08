package com.xub.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;

@Data
public class AiChatRequest {
    private Long sessionId;
    private Long projectId;
    @NotBlank(message = "Message is required")
    private String message;
    private String sessionType; // RESEARCH or DEVELOPMENT
    private String attachmentContext;
}
