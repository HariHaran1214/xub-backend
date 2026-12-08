package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.dto.NotificationDto;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotifications(Authentication auth) {
        User user = getUser(auth);
        List<NotificationDto> notifications = notificationService.getUserNotifications(user.getId());
        long unreadCount = notificationService.getUnreadCount(user.getId());
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "notifications", notifications,
                "unreadCount", unreadCount)));
    }

    @PostMapping("/read/{id}")
    public ResponseEntity<ApiResponse<String>> markAsRead(Authentication auth, @PathVariable Long id) {
        User user = getUser(auth);
        notificationService.markAsRead(id, user.getId());
        return ResponseEntity.ok(ApiResponse.success("Marked as read", null));
    }

    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<String>> markAllAsRead(Authentication auth) {
        User user = getUser(auth);
        notificationService.markAllAsRead(user.getId());
        return ResponseEntity.ok(ApiResponse.success("All notifications marked as read", null));
    }

    private User getUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
