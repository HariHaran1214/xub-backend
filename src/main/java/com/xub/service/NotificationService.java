package com.xub.service;

import com.xub.dto.NotificationDto;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.Notification;
import com.xub.model.User;
import com.xub.repository.NotificationRepository;
import com.xub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public void sendNotification(Long userId, String type, String title, String message) {
        sendNotification(userId, type, title, message, inferPriority(type), null);
    }

    @Transactional
    public void sendNotification(Long userId, String type, String title, String message,
                                 String priority, String actionUrl) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }

        Notification notification = Notification.builder()
                .user(user)
                .type(type)
                .title(title)
                .message(message)
                .priority(priority != null ? priority : inferPriority(type))
                .actionUrl(actionUrl)
                .build();
        notification = notificationRepository.save(notification);

        NotificationDto dto = toDto(notification);
        String roleTopic = "/topic/" + user.getRole().name().toLowerCase() + "/" + userId + "/notifications";
        messagingTemplate.convertAndSend(roleTopic, dto);
    }

    public void broadcastProjectStatus(Long projectId, String status, String summary) {
        messagingTemplate.convertAndSend("/topic/projects/" + projectId + "/status", Map.of(
                "projectId", projectId,
                "status", status,
                "summary", summary != null ? summary : "",
                "timestamp", System.currentTimeMillis()));
    }

    public List<NotificationDto> getUserNotifications(Long userId) {
        return notificationRepository.findByUser_IdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public long getUnreadCount(Long userId) {
        return notificationRepository.countByUser_IdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!notification.getUser().getId().equals(userId)) {
            throw new UnauthorizedException("You cannot modify another user's notification");
        }
        notification.setIsRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        List<Notification> unread = notificationRepository.findByUser_IdAndIsReadFalse(userId);
        if (unread.isEmpty()) {
            return;
        }
        unread.forEach(n -> n.setIsRead(true));
        notificationRepository.saveAll(unread);
    }

    private String inferPriority(String type) {
        if (type == null) return "INFO";
        return switch (type) {
            case "FUND_REQUEST", "FUND_REJECTED", "MILESTONE_REMINDER", "SUBSCRIPTION_EXPIRED", "KYC_FAILED" -> "URGENT";
            case "FUNDING_RECEIVED", "FUND_APPROVED", "PROJECT_APPROVED", "PROJECT_REJECTED", "TEAM_INVITE", "PAYOUT_PROCESSED" -> "IMPORTANT";
            default -> "INFO";
        };
    }

    private NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .isRead(n.getIsRead())
                .priority(n.getPriority() != null ? n.getPriority() : "INFO")
                .actionUrl(n.getActionUrl())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
