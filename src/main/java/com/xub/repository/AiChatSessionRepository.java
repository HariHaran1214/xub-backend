package com.xub.repository;

import com.xub.model.AiChatSession;
import com.xub.model.enums.ChatSessionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiChatSessionRepository extends JpaRepository<AiChatSession, Long> {
    List<AiChatSession> findByUser_IdOrderByUpdatedAtDesc(Long userId);

    List<AiChatSession> findByUser_IdAndSessionType(Long userId, ChatSessionType type);

    List<AiChatSession> findByProject_Id(Long projectId);

    List<AiChatSession> findBySharedWithExpertTrueOrderByUpdatedAtDesc();
}
