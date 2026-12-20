package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.PurchaseRequestStatus;

import java.time.LocalDateTime;

public record PurchaseRequestResponse(
        Long id,
        Long productId,
        String productTitle,
        Long buyerId,
        String buyerName,
        Long sellerId,
        String sellerName,
        PurchaseRequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Double buyerRating,
        Long buyerReviewCount,
        boolean buyerHasProfileImage
) {
}