package com.peermart.backend.event;

public record VerificationEmailEvent(
        String recipientEmail,
        String recipientName,
        String token
) {
}
