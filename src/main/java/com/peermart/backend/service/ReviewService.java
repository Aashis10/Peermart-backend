package com.peermart.backend.service;

import com.peermart.backend.dto.request.CreateReviewRequest;
import com.peermart.backend.dto.response.RatingSummaryResponse;
import com.peermart.backend.dto.response.ReviewResponse;
import com.peermart.backend.entity.*;
import com.peermart.backend.entity.enums.NotificationType;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.ReviewType;
import com.peermart.backend.repository.*;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final PurchaseRequestRepository purchaseRequestRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public ReviewService(
            ReviewRepository reviewRepository,
            PurchaseRequestRepository purchaseRequestRepository,
            UserRepository userRepository,
            NotificationService notificationService
    ) {
        this.reviewRepository = reviewRepository;
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public ReviewResponse createReview(CreateReviewRequest request) {

        // 1. Get authenticated user from JWT
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        String email = authentication.getName();

        User reviewer = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        // 2. Find purchase request
        PurchaseRequest purchaseRequest =
                purchaseRequestRepository.findById(
                        request.purchaseRequestId()
                ).orElseThrow(() ->
                        new IllegalArgumentException(
                                "Purchase request not found"));

        // 3. Verify transaction completion
        if (purchaseRequest.getHandoverVerifiedAt() == null ||
                purchaseRequest.getProduct().getStatus()
                        != ProductStatus.SOLD) {

            throw new IllegalArgumentException(
                    "Reviews are allowed only after successful handover");
        }

        // 4. Identify buyer and seller
        User buyer = purchaseRequest.getBuyer();

        User seller = purchaseRequest.getProduct().getSeller();

        User reviewee;
        ReviewType reviewType;

        // 5. Determine review direction
        if (reviewer.getId().equals(buyer.getId())) {

            reviewee = seller;
            reviewType = ReviewType.SELLER;

        } else if (reviewer.getId().equals(seller.getId())) {

            reviewee = buyer;
            reviewType = ReviewType.BUYER;

        } else {

            throw new IllegalArgumentException(
                    "You are not part of this transaction");
        }

        // 6. Prevent duplicate reviews
        if (reviewRepository
                .existsByPurchaseRequest_IdAndReviewer_Id(
                        purchaseRequest.getId(),
                        reviewer.getId())) {

            throw new IllegalArgumentException(
                    "You have already reviewed this transaction");
        }

        // 7. Create review
        Review review = new Review();

        review.setPurchaseRequest(purchaseRequest);
        review.setReviewer(reviewer);
        review.setReviewee(reviewee);
        review.setReviewType(reviewType);
        review.setRating(request.rating());
        review.setComment(request.comment());

        Review savedReview = reviewRepository.save(review);

        notificationService.createNotification(
                reviewee,
                "New Rating Received",
                reviewer.getFullName() + " rated you " + request.rating() + "/5 for \""
                        + purchaseRequest.getProduct().getTitle() + "\".",
                NotificationType.NEW_RATING_RECEIVED,
                savedReview.getId(),
                "REVIEW"
        );

        // 8. Return response
        return mapToResponse(savedReview);
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getUserReviews(Long userId) {

        return reviewRepository
                .findByReviewee_IdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RatingSummaryResponse getRatingSummary(Long userId) {

        Double buyerRating = reviewRepository.findAverageRating(
                userId,
                ReviewType.BUYER
        );

        Double sellerRating = reviewRepository.findAverageRating(
                userId,
                ReviewType.SELLER
        );

        Long buyerCount = reviewRepository.countByReviewee_IdAndReviewType(
                userId,
                ReviewType.BUYER
        );

        Long sellerCount = reviewRepository.countByReviewee_IdAndReviewType(
                userId,
                ReviewType.SELLER
        );

        return new RatingSummaryResponse(
                userId,
                buyerRating == null ? 0.0 : buyerRating,
                buyerCount,
                sellerRating == null ? 0.0 : sellerRating,
                sellerCount
        );
    }



    private ReviewResponse mapToResponse(Review review) {

        return new ReviewResponse(
                review.getId(),
                review.getPurchaseRequest().getId(),
                review.getReviewer().getId(),
                review.getReviewer().getFullName(),
                review.getReviewee().getId(),
                review.getReviewee().getFullName(),
                review.getReviewType(),
                review.getRating(),
                review.getComment(),
                review.getCreatedAt()
        );
    }
}