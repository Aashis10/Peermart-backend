package com.peermart.backend.repository;

import com.peermart.backend.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Page<Message> findByConversation_IdOrderByCreatedAtAsc(Long conversationId, Pageable pageable);

    Optional<Message> findTopByConversation_IdOrderByCreatedAtDesc(Long conversationId);

    long countByConversation_IdAndSender_IdNotAndIsReadFalse(Long conversationId, Long userId);

    @Query("""
            SELECT COUNT(m) FROM Message m
            WHERE (m.conversation.participantOne.id = :userId OR m.conversation.participantTwo.id = :userId)
              AND m.sender.id <> :userId
              AND m.isRead = false
            """)
    long countTotalUnreadMessagesForUser(@Param("userId") Long userId);

    @Query("""
            SELECT m.id FROM Message m
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :userId
              AND m.isRead = false
            """)
    List<Long> findUnreadMessageIds(
            @Param("conversationId") Long conversationId,
            @Param("userId") Long userId
    );

    @Modifying
    @Query("""
            UPDATE Message m
            SET m.isRead = true
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :userId
              AND m.isRead = false
            """)
    int markMessagesAsRead(
            @Param("conversationId") Long conversationId,
            @Param("userId") Long userId
    );
}
