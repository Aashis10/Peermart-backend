
package com.peermart.backend.service;

import com.peermart.backend.dto.request.VerifyHandoverOtpRequest;
import com.peermart.backend.dto.response.HandoverOtpResponse;
import com.peermart.backend.dto.response.PurchaseRequestResponse;
import com.peermart.backend.dto.response.RegenerateOtpResponse;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.PurchaseRequest;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.NotificationType;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.PurchaseRequestStatus;
import com.peermart.backend.entity.enums.ReviewType;
import com.peermart.backend.event.TransactionalEmailEvent;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.PurchaseRequestRepository;
import com.peermart.backend.repository.ReviewRepository;
import com.peermart.backend.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PurchaseRequestService {

    private final PurchaseRequestRepository purchaseRequestRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final HandoverOtpEncryptionService encryptionService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final ReviewRepository reviewRepository;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    private final SecureRandom secureRandom = new SecureRandom();

    public PurchaseRequestService(
            PurchaseRequestRepository purchaseRequestRepository,
            ProductRepository productRepository,
            UserRepository userRepository,
            HandoverOtpEncryptionService encryptionService,
            NotificationService notificationService,
            ApplicationEventPublisher eventPublisher,
            ReviewRepository reviewRepository
    ) {
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.encryptionService = encryptionService;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.reviewRepository = reviewRepository;
    }

    private User getAuthenticatedUser() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"
                ));
    }

    @Transactional
    public PurchaseRequestResponse createRequest(Long productId) {

        User buyer = getAuthenticatedUser();

        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"
                ));

        if (product.getSeller().getId().equals(buyer.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "You cannot request your own product"
            );
        }

        if (product.isRemovedByAdmin() || product.getStatus() != ProductStatus.AVAILABLE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Product is not available"
            );
        }

        PurchaseRequest existing = purchaseRequestRepository
                .findByBuyer_IdAndProduct_Id(buyer.getId(), productId)
                .orElse(null);

        if (existing != null && existing.getStatus() != PurchaseRequestStatus.REJECTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You have already requested this product"
            );
        }

        PurchaseRequest request = existing != null ? existing : new PurchaseRequest();
        request.setBuyer(buyer);
        request.setProduct(product);
        request.setStatus(PurchaseRequestStatus.PENDING);
        request.setReservationExpiresAt(null);
        request.setHandoverOtpExpiresAt(null);
        request.setHandoverOtpEncrypted(null);
        request.setHandoverOtpHash(null);
        request.setHandoverVerifiedAt(null);
        request.setOtpFailedAttempts(0);

        PurchaseRequest savedRequest = purchaseRequestRepository.save(request);

        User seller = product.getSeller();
        notificationService.createNotification(
                seller,
                "New Purchase Request Received",
                buyer.getFullName() + " sent a purchase request for \"" + product.getTitle() + "\".",
                NotificationType.PURCHASE_REQUEST_RECEIVED,
                savedRequest.getId(),
                "PURCHASE_REQUEST"
        );
        eventPublisher.publishEvent(new TransactionalEmailEvent(
                seller.getEmail(),
                seller.getFullName(),
                "New purchase request for " + product.getTitle(),
                "New Purchase Request Received",
                buyer.getFullName() + " has requested to purchase your listing \"" + product.getTitle()
                        + "\". Log in to PeerMart to accept or reject this request.",
                "View Purchase Requests",
                "/profile"
        ));

        return mapToResponse(savedRequest);
    }

    @Transactional(readOnly = true)
    public List<PurchaseRequestResponse> getSentRequests() {

        User buyer = getAuthenticatedUser();

        List<PurchaseRequest> requests = purchaseRequestRepository
                .findByBuyer_IdOrderByCreatedAtDesc(buyer.getId());
        return mapListToResponses(requests);
    }

    @Transactional(readOnly = true)
    public List<PurchaseRequestResponse> getReceivedRequests() {

        User seller = getAuthenticatedUser();

        List<PurchaseRequest> requests = purchaseRequestRepository
                .findByProduct_Seller_IdOrderByCreatedAtDesc(seller.getId());
        return mapListToResponses(requests);
    }

    @Transactional
    public PurchaseRequestResponse acceptRequest(Long requestId) {

        User seller = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        Product product = productRepository.findByIdForUpdate(
                request.getProduct().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found"
        ));

        if (!product.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not the owner of this product"
            );
        }

        if (request.getStatus() != PurchaseRequestStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Request is not pending"
            );
        }

        if (product.isRemovedByAdmin() || product.getStatus() != ProductStatus.AVAILABLE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Product is not available"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiry = now.plusHours(72);

        // Generate a six-digit OTP.
        String otp = String.format(
                "%06d",
                secureRandom.nextInt(1_000_000)
        );

        request.setStatus(PurchaseRequestStatus.ACCEPTED);
        request.setReservationExpiresAt(expiry);
        request.setHandoverOtpExpiresAt(expiry);
        request.setOtpFailedAttempts(0);

        // Store encrypted OTP for buyer retrieval.
        request.setHandoverOtpEncrypted(
                encryptionService.encrypt(otp)
        );

        // Store BCrypt hash for OTP verification.
        request.setHandoverOtpHash(
                passwordEncoder.encode(otp)
        );

        product.setStatus(ProductStatus.RESERVED);

        List<PurchaseRequest> otherRequests =
                purchaseRequestRepository.findByProduct_IdAndStatus(
                        product.getId(),
                        PurchaseRequestStatus.PENDING
                );

        for (PurchaseRequest other : otherRequests) {
            if (!other.getId().equals(request.getId())) {
                other.setStatus(PurchaseRequestStatus.REJECTED);
            }
        }

        purchaseRequestRepository.saveAll(otherRequests);
        PurchaseRequest savedRequest = purchaseRequestRepository.saveAndFlush(request);

        User buyer = savedRequest.getBuyer();
        notificationService.createNotification(
                buyer,
                "Purchase Request Accepted",
                "Your purchase request for \"" + product.getTitle()
                        + "\" was accepted. The product is reserved for you for 72 hours.",
                NotificationType.PURCHASE_REQUEST_ACCEPTED,
                savedRequest.getId(),
                "PURCHASE_REQUEST"
        );
        notificationService.createNotification(
                seller,
                "Product Reservation Created",
                "\"" + product.getTitle() + "\" is now reserved for " + buyer.getFullName()
                        + " for 72 hours until handover verification.",
                NotificationType.PRODUCT_RESERVATION_CREATED,
                savedRequest.getId(),
                "PURCHASE_REQUEST"
        );
        eventPublisher.publishEvent(new TransactionalEmailEvent(
                buyer.getEmail(),
                buyer.getFullName(),
                "Your purchase request for " + product.getTitle() + " was accepted!",
                "Purchase Request Accepted",
                "Good news! " + seller.getFullName() + " accepted your purchase request for \""
                        + product.getTitle() + "\". Your reservation is valid for 72 hours. "
                        + "View your handover OTP on PeerMart and share it with the seller during physical handover.",
                "View Handover Details",
                "/profile"
        ));

        for (PurchaseRequest other : otherRequests) {
            if (!other.getId().equals(savedRequest.getId())) {
                User otherBuyer = other.getBuyer();
                notificationService.createNotification(
                        otherBuyer,
                        "Purchase Request Rejected",
                        "Your purchase request for \"" + product.getTitle()
                                + "\" was declined because the seller accepted another request.",
                        NotificationType.PURCHASE_REQUEST_REJECTED,
                        other.getId(),
                        "PURCHASE_REQUEST"
                );
                eventPublisher.publishEvent(new TransactionalEmailEvent(
                        otherBuyer.getEmail(),
                        otherBuyer.getFullName(),
                        "Update on your purchase request for " + product.getTitle(),
                        "Purchase Request Declined",
                        "Your purchase request for \"" + product.getTitle()
                                + "\" was declined because the seller accepted another offer.",
                        "Browse Marketplace",
                        "/products"
                ));
            }
        }

        return mapToResponse(savedRequest);
    }

    @Transactional
    public PurchaseRequestResponse rejectRequest(Long requestId) {

        User seller = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        if (!request.getProduct().getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not the owner of this product"
            );
        }

        if (request.getStatus() != PurchaseRequestStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Request is not pending"
            );
        }

        request.setStatus(PurchaseRequestStatus.REJECTED);

        PurchaseRequest savedRequest = purchaseRequestRepository.saveAndFlush(request);

        User buyer = savedRequest.getBuyer();
        Product product = savedRequest.getProduct();
        notificationService.createNotification(
                buyer,
                "Purchase Request Rejected",
                "Your purchase request for \"" + product.getTitle() + "\" was rejected by the seller.",
                NotificationType.PURCHASE_REQUEST_REJECTED,
                savedRequest.getId(),
                "PURCHASE_REQUEST"
        );
        eventPublisher.publishEvent(new TransactionalEmailEvent(
                buyer.getEmail(),
                buyer.getFullName(),
                "Your purchase request for " + product.getTitle() + " was rejected",
                "Purchase Request Rejected",
                "Unfortunately, the seller rejected your purchase request for \"" + product.getTitle()
                        + "\". You can continue browsing other available listings on PeerMart.",
                "Browse Marketplace",
                "/products"
        ));

        return mapToResponse(savedRequest);
    }

    // BUYER: Retrieve the OTP after seller accepts the request.
    @Transactional(readOnly = true)
    public HandoverOtpResponse getHandoverOtp(Long requestId) {

        User buyer = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        if (!request.getBuyer().getId().equals(buyer.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the buyer can view this OTP"
            );
        }

        if (request.getStatus() != PurchaseRequestStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Request has not been accepted"
            );
        }

        if (request.getReservationExpiresAt() == null ||
                LocalDateTime.now().isAfter(request.getReservationExpiresAt())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Reservation has expired"
            );
        }

        if (request.getHandoverOtpEncrypted() == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "OTP is no longer available"
            );
        }

        String otp = encryptionService.decrypt(
                request.getHandoverOtpEncrypted()
        );

        return new HandoverOtpResponse(
                request.getId(),
                otp,
                "Share this OTP with the seller during physical handover"
        );
    }

    // BUYER: Regenerate the handover OTP (max 3 times per hour).
    @Transactional
    public RegenerateOtpResponse regenerateHandoverOtp(Long requestId) {

        User buyer = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        if (!request.getBuyer().getId().equals(buyer.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the buyer can regenerate this OTP"
            );
        }

        Product product = productRepository.findByIdForUpdate(
                request.getProduct().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found"
        ));

        if (request.getStatus() != PurchaseRequestStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Request has not been accepted"
            );
        }

        if (product.getStatus() != ProductStatus.RESERVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Product is not reserved"
            );
        }

        if (request.getHandoverVerifiedAt() != null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Handover has already been verified"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        if (request.getReservationExpiresAt() == null ||
                now.isAfter(request.getReservationExpiresAt())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Reservation has expired"
            );
        }

        LocalDateTime windowStart = request.getOtpRegenWindowStartedAt();
        if (windowStart == null || windowStart.isBefore(now.minusHours(1))) {
            request.setOtpRegenCount(0);
            request.setOtpRegenWindowStartedAt(now);
            windowStart = now;
        }

        if (request.getOtpRegenCount() >= 3) {
            long minutesRemaining = Math.max(
                    1,
                    Duration.between(now, windowStart.plusHours(1)).toMinutes() + 1
            );
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "You can regenerate the OTP only 3 times per hour. Try again in "
                            + minutesRemaining + " minutes."
            );
        }

        request.setOtpRegenCount(request.getOtpRegenCount() + 1);
        request.setOtpFailedAttempts(0);

        String otp = String.format(
                "%06d",
                secureRandom.nextInt(1_000_000)
        );

        request.setHandoverOtpEncrypted(encryptionService.encrypt(otp));
        request.setHandoverOtpHash(passwordEncoder.encode(otp));

        purchaseRequestRepository.save(request);

        int remaining = Math.max(0, 3 - request.getOtpRegenCount());
        return new RegenerateOtpResponse(
                request.getId(),
                otp,
                remaining,
                "New OTP generated. Share this OTP with the seller during physical handover"
        );
    }

    // SELLER: Enter the OTP provided by the buyer.
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public PurchaseRequestResponse verifyHandoverOtp(
            Long requestId,
            VerifyHandoverOtpRequest otpRequest
    ) {

        User seller = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        Product product = productRepository.findByIdForUpdate(
                request.getProduct().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found"
        ));

        if (!product.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the seller can verify the handover OTP"
            );
        }

        if (request.getStatus() != PurchaseRequestStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Request is not accepted"
            );
        }

        if (product.getStatus() != ProductStatus.RESERVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Product is not reserved"
            );
        }

        if (request.getHandoverOtpExpiresAt() == null ||
                LocalDateTime.now().isAfter(request.getHandoverOtpExpiresAt())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Handover OTP has expired"
            );
        }

        if (request.getOtpFailedAttempts() >= 5) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed OTP attempts. Handover OTP is locked."
            );
        }

        if (request.getHandoverOtpHash() == null ||
                !passwordEncoder.matches(
                        otpRequest.otp(),
                        request.getHandoverOtpHash()
                )) {
            request.setOtpFailedAttempts(request.getOtpFailedAttempts() + 1);
            purchaseRequestRepository.save(request);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid OTP"
            );
        }

        request.setHandoverVerifiedAt(LocalDateTime.now());

        // Remove the retrievable OTP after successful verification.
        request.setHandoverOtpEncrypted(null);

        product.setStatus(ProductStatus.SOLD);

        PurchaseRequest savedRequest = purchaseRequestRepository.save(request);

        notifyTransactionCompleted(savedRequest, product);

        return mapToResponse(savedRequest);
    }

    // Automatically check expired reservations every minute.
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void expireReservations() {

        LocalDateTime now = LocalDateTime.now();

        List<PurchaseRequest> expiredRequests =
                purchaseRequestRepository
                        .findByStatusAndReservationExpiresAtBeforeAndHandoverVerifiedAtIsNull(
                                PurchaseRequestStatus.ACCEPTED,
                                now
                        );

        for (PurchaseRequest request : expiredRequests) {

            Product product = productRepository.findByIdForUpdate(
                    request.getProduct().getId()
            ).orElse(null);

            if (product != null &&
                    product.getStatus() == ProductStatus.RESERVED) {

                product.setStatus(ProductStatus.REQUIRES_REVIEW);

                // Do not allow expired OTP retrieval.
                request.setHandoverOtpEncrypted(null);

                User seller = product.getSeller();
                boolean created = notificationService.createNotification(
                        seller,
                        "Handover Confirmation Required",
                        "The 72-hour reservation for \"" + product.getTitle()
                                + "\" has expired. Please confirm whether the sale happened or reopen the listing.",
                        NotificationType.HANDOVER_CONFIRMATION_REQUIRED,
                        request.getId(),
                        "PURCHASE_REQUEST"
                );
                if (created) {
                    eventPublisher.publishEvent(new TransactionalEmailEvent(
                            seller.getEmail(),
                            seller.getFullName(),
                            "Action required: Confirm handover for " + product.getTitle(),
                            "Handover Confirmation Required",
                            "The reservation for \"" + product.getTitle()
                                    + "\" has expired without OTP verification. Please log in to PeerMart to confirm if the sale was completed or reopen the product.",
                            "Review Listing",
                            "/profile"
                    ));
                }
            }
        }
    }

    // Notify buyer and seller when an active reservation is approaching expiration (within 12 hours).
    @Scheduled(fixedRate = 300000)
    @Transactional
    public void notifyExpiringReservations() {

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime reminderWindowEnd = now.plusHours(12);

        List<PurchaseRequest> expiringSoon = purchaseRequestRepository
                .findByStatusAndReservationExpiresAtBetweenAndHandoverVerifiedAtIsNull(
                        PurchaseRequestStatus.ACCEPTED,
                        now,
                        reminderWindowEnd
                );

        for (PurchaseRequest request : expiringSoon) {
            Product product = request.getProduct();
            if (product.getStatus() != ProductStatus.RESERVED) {
                continue;
            }

            User buyer = request.getBuyer();
            User seller = product.getSeller();

            boolean buyerNotified = notificationService.createNotification(
                    buyer,
                    "Reservation Expiring Soon",
                    "Your reservation for \"" + product.getTitle()
                            + "\" expires within 12 hours. Complete the handover with the seller soon.",
                    NotificationType.RESERVATION_EXPIRING_SOON,
                    request.getId(),
                    "PURCHASE_REQUEST"
            );
            if (buyerNotified) {
                eventPublisher.publishEvent(new TransactionalEmailEvent(
                        buyer.getEmail(),
                        buyer.getFullName(),
                        "Reminder: Reservation expiring soon for " + product.getTitle(),
                        "Reservation Expiring Soon",
                        "Your reservation for \"" + product.getTitle()
                                + "\" will expire within 12 hours. Please complete the physical handover and share your OTP with the seller.",
                        "View Handover Details",
                        "/profile"
                ));
            }

            boolean sellerNotified = notificationService.createNotification(
                    seller,
                    "Reservation Expiring Soon",
                    "The reservation for \"" + product.getTitle()
                            + "\" expires within 12 hours. Verify the buyer's handover OTP to complete the sale.",
                    NotificationType.RESERVATION_EXPIRING_SOON,
                    request.getId(),
                    "PURCHASE_REQUEST"
            );
            if (sellerNotified) {
                eventPublisher.publishEvent(new TransactionalEmailEvent(
                        seller.getEmail(),
                        seller.getFullName(),
                        "Reminder: Reservation expiring soon for " + product.getTitle(),
                        "Reservation Expiring Soon",
                        "The reservation for \"" + product.getTitle()
                                + "\" will expire within 12 hours. Remember to verify the buyer's handover OTP upon delivery.",
                        "View Requests",
                        "/profile"
                ));
            }
        }
    }

    // SELLER: Confirm the transaction happened even though OTP expired.
    @Transactional
    public PurchaseRequestResponse confirmExpiredSale(Long requestId) {

        User seller = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        Product product = productRepository.findByIdForUpdate(
                request.getProduct().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found"
        ));

        if (!product.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You are not the seller"
            );
        }

        if (product.getStatus() != ProductStatus.REQUIRES_REVIEW) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Product does not require review"
            );
        }

        product.setStatus(ProductStatus.SOLD);

        notifyTransactionCompleted(request, product);

        return mapToResponse(request);
    }

    // SELLER: Reopen the product if the exchange did not happen.
    @Transactional
    public PurchaseRequestResponse reopenExpiredProduct(Long requestId) {

        User seller = getAuthenticatedUser();

        PurchaseRequest request = purchaseRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Purchase request not found"
                ));

        Product product = productRepository.findByIdForUpdate(
                request.getProduct().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found"
        ));

        if (!product.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You are not the seller"
            );
        }

        if (product.getStatus() != ProductStatus.REQUIRES_REVIEW) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Product does not require review"
            );
        }

        product.setStatus(ProductStatus.AVAILABLE);
        request.setStatus(PurchaseRequestStatus.REJECTED);
        request.setHandoverOtpHash(null);
        request.setHandoverOtpEncrypted(null);
        request.setOtpFailedAttempts(0);

        PurchaseRequest savedRequest = purchaseRequestRepository.save(request);

        User buyer = savedRequest.getBuyer();
        notificationService.createNotification(
                buyer,
                "Reservation Expired & Product Reopened",
                "The reservation for \"" + product.getTitle()
                        + "\" expired without handover confirmation and the seller reopened the listing.",
                NotificationType.PURCHASE_REQUEST_REJECTED,
                savedRequest.getId(),
                "PURCHASE_REQUEST"
        );
        eventPublisher.publishEvent(new TransactionalEmailEvent(
                buyer.getEmail(),
                buyer.getFullName(),
                "Reservation expired for " + product.getTitle(),
                "Reservation Expired",
                "The reservation for \"" + product.getTitle()
                        + "\" expired without handover confirmation, so the seller has reopened the listing.",
                "Browse Marketplace",
                "/products"
        ));

        return mapToResponse(savedRequest);
    }

    private void notifyTransactionCompleted(PurchaseRequest request, Product product) {
        User buyer = request.getBuyer();
        User seller = product.getSeller();

        notificationService.createNotification(
                buyer,
                "Transaction Completed",
                "Your purchase of \"" + product.getTitle()
                        + "\" is complete! You can now rate the seller.",
                NotificationType.TRANSACTION_COMPLETED,
                request.getId(),
                "PURCHASE_REQUEST"
        );
        notificationService.createNotification(
                seller,
                "Transaction Completed",
                "Your sale of \"" + product.getTitle()
                        + "\" is complete! You can now rate the buyer.",
                NotificationType.TRANSACTION_COMPLETED,
                request.getId(),
                "PURCHASE_REQUEST"
        );

        eventPublisher.publishEvent(new TransactionalEmailEvent(
                buyer.getEmail(),
                buyer.getFullName(),
                "Transaction completed: " + product.getTitle(),
                "Transaction Completed",
                "Your purchase of \"" + product.getTitle()
                        + "\" has been completed. Thank you for using PeerMart! You can now leave a rating for the seller.",
                "View Purchase History",
                "/profile"
        ));
        eventPublisher.publishEvent(new TransactionalEmailEvent(
                seller.getEmail(),
                seller.getFullName(),
                "Sale completed: " + product.getTitle(),
                "Transaction Completed",
                "Your sale of \"" + product.getTitle()
                        + "\" has been completed. Thank you for selling on PeerMart! You can now leave a rating for the buyer.",
                "View Sales History",
                "/profile"
        ));
    }

    private List<PurchaseRequestResponse> mapListToResponses(List<PurchaseRequest> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }

        List<Long> buyerIds = new ArrayList<>();
        for (PurchaseRequest req : requests) {
            Long buyerId = req.getBuyer().getId();
            if (!buyerIds.contains(buyerId)) {
                buyerIds.add(buyerId);
            }
        }

        Map<Long, double[]> statsByBuyer = new HashMap<>();
        List<Object[]> rows = reviewRepository.findRatingStatsByUserIdsAndType(buyerIds, ReviewType.BUYER);
        for (Object[] row : rows) {
            Long userId = (Long) row[0];
            Double avg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            Long count = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            statsByBuyer.put(userId, new double[]{avg, count});
        }

        List<PurchaseRequestResponse> result = new ArrayList<>(requests.size());
        for (PurchaseRequest req : requests) {
            double[] stat = statsByBuyer.get(req.getBuyer().getId());
            Double avg = stat != null ? stat[0] : 0.0;
            Long count = stat != null ? (long) stat[1] : 0L;
            result.add(buildResponse(req, avg, count));
        }
        return result;
    }

    private PurchaseRequestResponse mapToResponse(PurchaseRequest request) {
        Long buyerId = request.getBuyer().getId();
        Double avg = reviewRepository.findAverageRating(buyerId, ReviewType.BUYER);
        Long count = reviewRepository.countByReviewee_IdAndReviewType(buyerId, ReviewType.BUYER);
        return buildResponse(
                request,
                avg == null ? 0.0 : avg,
                count == null ? 0L : count
        );
    }

    private PurchaseRequestResponse buildResponse(
            PurchaseRequest request,
            Double buyerRating,
            Long buyerReviewCount
    ) {
        Product product = request.getProduct();
        User buyer = request.getBuyer();
        User seller = product.getSeller();

        return new PurchaseRequestResponse(
                request.getId(),
                product.getId(),
                product.getTitle(),
                buyer.getId(),
                buyer.getFullName(),
                seller.getId(),
                seller.getFullName(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                buyerRating,
                buyerReviewCount,
                buyer.getProfileImageFile() != null && !buyer.getProfileImageFile().isBlank()
        );
    }
}
