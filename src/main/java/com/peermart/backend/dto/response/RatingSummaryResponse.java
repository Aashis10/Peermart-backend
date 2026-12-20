package com.peermart.backend.dto.response;

public record RatingSummaryResponse(
        Long userId,
        Double buyerRating,
        Long buyerReviewCount,
        Double sellerRating,
        Long sellerReviewCount
) {
}
