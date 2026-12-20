package com.peermart.backend.dto.response;

import java.time.LocalDateTime;

public record ConversationResponse(
        Long id,
        Long otherParticipantId,
        String otherParticipantName,
        Long relatedProductId,
        String relatedProductTitle,
        String lastMessage,
        LocalDateTime lastMessageAt,
        long unreadCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
