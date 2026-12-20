package com.peermart.backend.dto.response;

public record AdminDashboardResponse(
        long totalUsers,
        long verifiedUsers,
        long unverifiedUsers,
        long blockedUsers,
        long newUsersLast7Days,
        long availableProducts,
        long reservedProducts,
        long requiresReviewProducts,
        long soldProducts,
        long removedProducts,
        long pendingRequests,
        long acceptedRequests,
        long rejectedRequests,
        long completedSales,
        long openReports
) {
}
