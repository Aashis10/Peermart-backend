package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.NotificationType;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String title,
        String message,
        NotificationType notificationType,
        boolean isRead,
        LocalDateTime createdAt,
        Long relatedEntityId,
        String relatedEntityType
) {
}
