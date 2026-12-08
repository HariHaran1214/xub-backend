package com.xub.service;

import com.xub.model.AuditLog;
import com.xub.model.User;
import com.xub.repository.AuditLogRepository;
import com.xub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public void log(Long userId, String action, String entityType, Long entityId, String details) {
        try {
            User user = userId != null ? userRepository.findById(userId).orElse(null) : null;
            AuditLog entry = AuditLog.builder()
                    .user(user)
                    .action(action)
                    .entityType(entityType)
                    .entityId(entityId)
                    .details(details)
                    .build();
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("Failed to record audit log {}: {}", action, e.getMessage());
        }
    }
}

