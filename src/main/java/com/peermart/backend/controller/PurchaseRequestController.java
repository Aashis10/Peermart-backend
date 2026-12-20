
package com.peermart.backend.controller;

import com.peermart.backend.dto.request.VerifyHandoverOtpRequest;
import com.peermart.backend.dto.response.HandoverOtpResponse;
import com.peermart.backend.dto.response.PurchaseRequestResponse;
import com.peermart.backend.dto.response.RegenerateOtpResponse;
import com.peermart.backend.service.PurchaseRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/purchase-requests")
public class PurchaseRequestController {

    private final PurchaseRequestService purchaseRequestService;

    public PurchaseRequestController(
            PurchaseRequestService purchaseRequestService
    ) {
        this.purchaseRequestService = purchaseRequestService;
    }

    @PostMapping("/product/{productId}")
    public ResponseEntity<PurchaseRequestResponse> createRequest(
            @PathVariable Long productId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(purchaseRequestService.createRequest(productId));
    }

    @GetMapping("/sent")
    public ResponseEntity<List<PurchaseRequestResponse>> getSentRequests() {
        return ResponseEntity.ok(
                purchaseRequestService.getSentRequests()
        );
    }

    @GetMapping("/received")
    public ResponseEntity<List<PurchaseRequestResponse>> getReceivedRequests() {
        return ResponseEntity.ok(
                purchaseRequestService.getReceivedRequests()
        );
    }

    @PutMapping("/{requestId}/accept")
    public ResponseEntity<PurchaseRequestResponse> acceptRequest(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.acceptRequest(requestId)
        );
    }

    @PutMapping("/{requestId}/reject")
    public ResponseEntity<PurchaseRequestResponse> rejectRequest(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.rejectRequest(requestId)
        );
    }

    // Buyer retrieves the OTP.
    @GetMapping("/{requestId}/handover-otp")
    public ResponseEntity<HandoverOtpResponse> getHandoverOtp(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.getHandoverOtp(requestId)
        );
    }

    // Buyer regenerates the handover OTP.
    @PostMapping("/{requestId}/regenerate-otp")
    public ResponseEntity<RegenerateOtpResponse> regenerateOtp(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.regenerateHandoverOtp(requestId)
        );
    }

    // Seller submits the OTP.
    @PostMapping("/{requestId}/verify-handover")
    public ResponseEntity<PurchaseRequestResponse> verifyHandoverOtp(
            @PathVariable Long requestId,
            @Valid @RequestBody VerifyHandoverOtpRequest request
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.verifyHandoverOtp(requestId, request)
        );
    }

    // Seller confirms a sale after reservation expiration.
    @PutMapping("/{requestId}/confirm-expired-sale")
    public ResponseEntity<PurchaseRequestResponse> confirmExpiredSale(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.confirmExpiredSale(requestId)
        );
    }

    // Seller reopens an expired product.
    @PutMapping("/{requestId}/reopen-expired-product")
    public ResponseEntity<PurchaseRequestResponse> reopenExpiredProduct(
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                purchaseRequestService.reopenExpiredProduct(requestId)
        );
    }
}
