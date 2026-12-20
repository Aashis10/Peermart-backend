
package com.peermart.backend.dto.response;

import java.time.LocalDateTime;

public record ProductImageResponse(
        Long id,
        String fileName,
        String contentType,
        String imageUrl,
        LocalDateTime uploadedAt
) {
}

