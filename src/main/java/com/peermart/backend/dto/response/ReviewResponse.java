
package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.ReviewType;
import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        Long purchaseRequestId,
        Long reviewerId,
        String reviewerName,
        Long revieweeId,
        String revieweeName,
        ReviewType reviewType,
        Integer rating,
        String comment,
        LocalDateTime createdAt
) {
}