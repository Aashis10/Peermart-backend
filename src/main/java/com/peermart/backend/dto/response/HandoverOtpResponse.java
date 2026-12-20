

package com.peermart.backend.dto.response;

public record HandoverOtpResponse(
        Long requestId,
        String otp,
        String message
) {
}
