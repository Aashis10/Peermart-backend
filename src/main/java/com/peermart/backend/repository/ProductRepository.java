package com.peermart.backend.repository;

import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.enums.ProductStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository
        extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    List<Product> findBySellerId(Long sellerId);

    List<Product> findByStatus(ProductStatus status);

    List<Product> findByStatusAndRemovedByAdminFalse(ProductStatus status);

    long countByStatusAndRemovedByAdminFalse(ProductStatus status);

    long countByRemovedByAdminTrue();

    long countByCategory_Id(Long categoryId);

    Page<Product> findBySellerIdAndStatusAndRemovedByAdminFalse(
            Long sellerId,
            ProductStatus status,
            Pageable pageable
    );

    long countBySellerIdAndStatusAndRemovedByAdminFalse(Long sellerId, ProductStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findByIdForUpdate(
            @Param("id") Long id
    );
}