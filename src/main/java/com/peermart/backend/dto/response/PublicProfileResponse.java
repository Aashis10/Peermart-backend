package com.peermart.backend.dto.response;

import java.time.LocalDateTime;

public record PublicProfileResponse(
        Long userId,
        String fullName,
        boolean hasProfileImage,
        LocalDateTime profileImageUpdatedAt,
        LocalDateTime memberSince,
        Double buyerRating,
        Long buyerReviewCount,
        Double sellerRating,
        Long sellerReviewCount,
        long completedSales,
        long completedPurchases,
        long activeListings
) {
}
