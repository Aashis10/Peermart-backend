package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminProductResponse(
        Long id,
        String title,
        String description,
        BigDecimal price,
        ProductCondition condition,
        ProductStatus status,
        Long categoryId,
        String categoryName,
        Long sellerId,
        String sellerName,
        boolean removedByAdmin,
        String removalReason,
        LocalDateTime createdAt
) {
}
