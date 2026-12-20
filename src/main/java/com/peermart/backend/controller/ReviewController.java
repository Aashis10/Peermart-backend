
package com.peermart.backend.controller;

import com.peermart.backend.dto.request.CreateReviewRequest;
import com.peermart.backend.dto.response.RatingSummaryResponse;
import com.peermart.backend.dto.response.ReviewResponse;
import com.peermart.backend.service.ReviewService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    // Create a review
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse createReview(
            @Valid @RequestBody CreateReviewRequest request
    ) {
        return reviewService.createReview(request);
    }

    // Get all reviews received by a user
    @GetMapping("/user/{userId}")
    public List<ReviewResponse> getUserReviews(
            @PathVariable Long userId
    ) {
        return reviewService.getUserReviews(userId);
    }

    @GetMapping("/user/{userId}/summary")
    public RatingSummaryResponse getRatingSummary(
            @PathVariable Long userId
    ) {
        return reviewService.getRatingSummary(userId);
    }
}

