package com.peermart.backend.dto.response;

import java.time.LocalDateTime;

public record AdminCategoryResponse(
        Long id,
        String name,
        String description,
        long productCount,
        LocalDateTime createdAt
) {
}
