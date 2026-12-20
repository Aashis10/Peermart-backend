package com.peermart.backend.dto.response;

import java.time.LocalDateTime;

public record ChatMessageResponse(
        Long id,
        Long conversationId,
        Long senderId,
        String senderName,
        String content,
        boolean isRead,
        LocalDateTime createdAt
) {
}
