package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.PurchaseRequestStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record TransactionHistoryResponse(
        Long purchaseRequestId,
        PurchaseRequestStatus requestStatus,
        String transactionStatus,
        LocalDateTime completedAt,
        LocalDateTime createdAt,
        Long productId,
        String productTitle,
        String productDescription,
        BigDecimal price,
        ProductCondition condition,
        ProductStatus productStatus,
        Long categoryId,
        String categoryName,
        List<ProductImageResponse> images,
        Long buyerId,
        String buyerName,
        Long sellerId,
        String sellerName
) {
}
