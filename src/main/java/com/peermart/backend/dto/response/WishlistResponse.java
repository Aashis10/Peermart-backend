
package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WishlistResponse(
        Long wishlistId,
        Long productId,
        String title,
        String description,
        BigDecimal price,
        ProductCondition condition,
        ProductStatus status,
        String categoryName,
        Long sellerId,
        String sellerName,
        LocalDateTime savedAt
) {
}
