
package com.peermart.backend.entity;

import com.peermart.backend.entity.enums.PurchaseRequestStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "purchase_requests",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_buyer_product",
                        columnNames = {"buyer_id", "product_id"}
                )
        }
)
public class PurchaseRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id", nullable = false)
    private User buyer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseRequestStatus status = PurchaseRequestStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime reservationExpiresAt;

    @Column(length = 255)
    private String handoverOtpHash;

    @Column(length = 500)
    private String handoverOtpEncrypted;

    private LocalDateTime handoverOtpExpiresAt;

    private LocalDateTime handoverVerifiedAt;

    @Column(nullable = false, columnDefinition = "integer default 0")
    private int otpFailedAttempts = 0;

    @Column(nullable = false, columnDefinition = "integer default 0")
    private int otpRegenCount = 0;

    private LocalDateTime otpRegenWindowStartedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public PurchaseRequest() {
    }

    public Long getId() {
        return id;
    }

    public User getBuyer() {
        return buyer;
    }

    public void setBuyer(User buyer) {
        this.buyer = buyer;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public PurchaseRequestStatus getStatus() {
        return status;
    }

    public void setStatus(PurchaseRequestStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getReservationExpiresAt() {
        return reservationExpiresAt;
    }

    public void setReservationExpiresAt(LocalDateTime reservationExpiresAt) {
        this.reservationExpiresAt = reservationExpiresAt;
    }

    public String getHandoverOtpHash() {
        return handoverOtpHash;
    }

    public void setHandoverOtpHash(String handoverOtpHash) {
        this.handoverOtpHash = handoverOtpHash;
    }

    public String getHandoverOtpEncrypted() {
        return handoverOtpEncrypted;
    }

    public void setHandoverOtpEncrypted(String handoverOtpEncrypted) {
        this.handoverOtpEncrypted = handoverOtpEncrypted;
    }

    public LocalDateTime getHandoverOtpExpiresAt() {
        return handoverOtpExpiresAt;
    }

    public void setHandoverOtpExpiresAt(LocalDateTime handoverOtpExpiresAt) {
        this.handoverOtpExpiresAt = handoverOtpExpiresAt;
    }

    public LocalDateTime getHandoverVerifiedAt() {
        return handoverVerifiedAt;
    }

    public void setHandoverVerifiedAt(LocalDateTime handoverVerifiedAt) {
        this.handoverVerifiedAt = handoverVerifiedAt;
    }

    public int getOtpFailedAttempts() {
        return otpFailedAttempts;
    }

    public void setOtpFailedAttempts(int otpFailedAttempts) {
        this.otpFailedAttempts = otpFailedAttempts;
    }

    public int getOtpRegenCount() {
        return otpRegenCount;
    }

    public void setOtpRegenCount(int otpRegenCount) {
        this.otpRegenCount = otpRegenCount;
    }

    public LocalDateTime getOtpRegenWindowStartedAt() {
        return otpRegenWindowStartedAt;
    }

    public void setOtpRegenWindowStartedAt(LocalDateTime otpRegenWindowStartedAt) {
        this.otpRegenWindowStartedAt = otpRegenWindowStartedAt;
    }
}
