
package com.peermart.backend.repository;

import com.peermart.backend.entity.PurchaseRequest;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.PurchaseRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PurchaseRequestRepository
        extends JpaRepository<PurchaseRequest, Long> {

    boolean existsByBuyer_IdAndProduct_Id(Long buyerId, Long productId);

    Optional<PurchaseRequest> findByBuyer_IdAndProduct_Id(Long buyerId, Long productId);

    List<PurchaseRequest> findByBuyer_IdOrderByCreatedAtDesc(Long buyerId);

    List<PurchaseRequest> findByProduct_Seller_IdOrderByCreatedAtDesc(Long sellerId);

    List<PurchaseRequest> findByProduct_IdAndStatus(
            Long productId,
            PurchaseRequestStatus status
    );

    List<PurchaseRequest>
    findByStatusAndReservationExpiresAtBeforeAndHandoverVerifiedAtIsNull(
            PurchaseRequestStatus status,
            LocalDateTime currentTime
    );

    List<PurchaseRequest>
    findByStatusAndReservationExpiresAtBetweenAndHandoverVerifiedAtIsNull(
            PurchaseRequestStatus status,
            LocalDateTime start,
            LocalDateTime end
    );

    Page<PurchaseRequest> findByBuyer_IdAndStatusAndProduct_Status(
            Long buyerId,
            PurchaseRequestStatus status,
            ProductStatus productStatus,
            Pageable pageable
    );

    Page<PurchaseRequest> findByProduct_Seller_IdAndStatusAndProduct_Status(
            Long sellerId,
            PurchaseRequestStatus status,
            ProductStatus productStatus,
            Pageable pageable
    );

    long countByStatus(PurchaseRequestStatus status);

    long countByStatusAndProduct_Status(PurchaseRequestStatus status, ProductStatus productStatus);

    long countByBuyer_IdAndStatusAndProduct_Status(
            Long buyerId,
            PurchaseRequestStatus status,
            ProductStatus productStatus
    );

    long countByProduct_Seller_IdAndStatusAndProduct_Status(
            Long sellerId,
            PurchaseRequestStatus status,
            ProductStatus productStatus
    );
}
