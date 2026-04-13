package com.xub.repository;

import com.xub.model.AiChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {
    List<AiChatMessage> findBySession_IdOrderByCreatedAtAsc(Long sessionId);

    @Query("SELECT m FROM AiChatMessage m WHERE m.session.id = :sessionId ORDER BY m.createdAt DESC")
    List<AiChatMessage> findRecentMessages(Long sessionId, Pageable pageable);
}
