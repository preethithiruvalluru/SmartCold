package com.smartcold.repository;

import java.time.Instant;
import java.util.*;

import com.smartcold.entity.ChatMessage;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query has the user's ID, so nobody can read or clear the conversation of somebody else. */
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByUserIdAndConversationIdAndClearedAtIsNullOrderByIdDesc(
            Long userId, String conversationId, Limit limit);

    Optional<ChatMessage> findFirstByUserIdAndClearedAtIsNullOrderByIdDesc(Long userId);

    long countByUserIdAndSenderAndCreatedAtAfter(Long userId, ChatMessage.Sender sender, Instant time);

    @Modifying
    @Query("""
            update ChatMessage m set m.clearedAt = :time
            where m.userId = :userId and m.conversationId = :conversationId and m.clearedAt is null
            """)
    void clear(@Param("userId") Long userId, @Param("conversationId") String conversationId,
               @Param("time") Instant time);
}
