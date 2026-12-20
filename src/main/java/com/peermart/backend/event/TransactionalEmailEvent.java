package com.peermart.backend.event;

public record TransactionalEmailEvent(
        String recipientEmail,
        String recipientName,
        String subject,
        String heading,
        String bodyText,
        String ctaText,
        String ctaPath
) {
}
