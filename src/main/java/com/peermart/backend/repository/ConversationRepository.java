package com.peermart.backend.repository;

import com.peermart.backend.entity.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByParticipantOne_IdAndParticipantTwo_IdAndRelatedProduct_Id(
            Long participantOneId,
            Long participantTwoId,
            Long productId
    );

    Optional<Conversation> findByParticipantOne_IdAndParticipantTwo_IdAndRelatedProductIsNull(
            Long participantOneId,
            Long participantTwoId
    );

    @Query("""
            SELECT c FROM Conversation c
            WHERE c.participantOne.id = :userId OR c.participantTwo.id = :userId
            ORDER BY c.updatedAt DESC
            """)
    Page<Conversation> findByParticipantOrderByUpdatedAtDesc(
            @Param("userId") Long userId,
            Pageable pageable
    );
}
