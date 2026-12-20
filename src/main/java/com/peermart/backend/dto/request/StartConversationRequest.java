package com.peermart.backend.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StartConversationRequest(
        @NotNull(message = "Recipient ID is required")
        Long recipientId,

        Long productId,

        @Size(max = 2000, message = "Initial message cannot exceed 2000 characters")
        String initialMessage
) {
}
