package com.peermart.backend.dto.response;

public record RegenerateOtpResponse(
        Long requestId,
        String otp,
        int remainingRegenerations,
        String message
) {
}
