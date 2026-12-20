package com.peermart.backend.repository;

import com.peermart.backend.entity.Review;
import com.peermart.backend.entity.enums.ReviewType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByPurchaseRequest_IdAndReviewer_Id(
            Long purchaseRequestId,
            Long reviewerId
    );

    List<Review> findByReviewee_IdOrderByCreatedAtDesc(Long revieweeId);

    @Query("""
        SELECT AVG(r.rating)
        FROM Review r
        WHERE r.reviewee.id = :userId
        AND r.reviewType = :reviewType
    """)
    Double findAverageRating(
            @Param("userId") Long userId,
            @Param("reviewType") ReviewType reviewType
    );

    Long countByReviewee_IdAndReviewType(
            Long userId,
            ReviewType reviewType
    );

    @Query("""
            SELECT r.reviewee.id, AVG(r.rating), COUNT(r)
            FROM Review r
            WHERE r.reviewee.id IN :userIds
              AND r.reviewType = :reviewType
            GROUP BY r.reviewee.id
            """)
    List<Object[]> findRatingStatsByUserIdsAndType(
            @Param("userIds") List<Long> userIds,
            @Param("reviewType") ReviewType reviewType
    );
}