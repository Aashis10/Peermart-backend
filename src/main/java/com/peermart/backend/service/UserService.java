
package com.peermart.backend.service;

import com.peermart.backend.dto.request.CreateUserRequest;
import com.peermart.backend.dto.request.UpdateUserProfileRequest;
import com.peermart.backend.dto.response.ProductImageResponse;
import com.peermart.backend.dto.response.ProductResponse;
import com.peermart.backend.dto.response.PublicProfileResponse;
import com.peermart.backend.dto.response.RatingSummaryResponse;
import com.peermart.backend.dto.response.TransactionHistoryResponse;
import com.peermart.backend.dto.response.UserResponse;

import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.ProductImage;
import com.peermart.backend.entity.PurchaseRequest;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.PurchaseRequestStatus;
import com.peermart.backend.entity.enums.UserRole;

import com.peermart.backend.exception.ResourceNotFoundException;

import com.peermart.backend.repository.ProductImageRepository;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.PurchaseRequestRepository;
import com.peermart.backend.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserService {

    private static final long MAX_PROFILE_IMAGE_BYTES = 2 * 1024 * 1024;
    private static final Set<String> ALLOWED_IMAGE_TYPES =
            Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PurchaseRequestRepository purchaseRequestRepository;
    private final ProductImageRepository productImageRepository;
    private final ReviewService reviewService;
    private final Path profileUploadDirectory;

    public UserService(
            UserRepository userRepository,
            ProductRepository productRepository,
            PurchaseRequestRepository purchaseRequestRepository,
            ProductImageRepository productImageRepository,
            ReviewService reviewService,
            @Value("${app.upload.profile-dir:uploads/profiles}") String profileUploadDirectory
    ) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.productImageRepository = productImageRepository;
        this.reviewService = reviewService;
        this.profileUploadDirectory = Paths.get(profileUploadDirectory)
                .toAbsolutePath()
                .normalize();
    }

    // CREATE USER
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {

        if (userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException(
                    "Email already registered"
            );
        }

        User user = new User();

        user.setFullName(request.fullName());
        user.setEmail(request.email());

        User savedUser = userRepository.save(user);

        return mapToUserResponse(savedUser);
    }

    // GET CURRENT LOGGED-IN USER PROFILE
    @Transactional(readOnly = true)
    public UserResponse getMyProfile(String currentUserEmail) {

        User user = findUserByEmail(currentUserEmail);

        return mapToUserResponse(user);
    }

    // UPDATE CURRENT LOGGED-IN USER PROFILE
    @Transactional
    public UserResponse updateMyProfile(
            String currentUserEmail,
            UpdateUserProfileRequest request
    ) {

        User user = findUserByEmail(currentUserEmail);

        user.setFullName(request.fullName());

        User updatedUser = userRepository.save(user);

        return mapToUserResponse(updatedUser);
    }

    // GET CURRENT USER'S PRODUCTS
    @Transactional(readOnly = true)
    public List<ProductResponse> getMyProducts(String currentUserEmail) {

        User user = findUserByEmail(currentUserEmail);

        List<Product> products =
                productRepository.findBySellerId(user.getId());

        return products.stream()
                .map(this::mapToProductResponse)
                .toList();
    }

    // GET CURRENT USER'S COMPLETED PURCHASES
    @Transactional(readOnly = true)
    public Page<TransactionHistoryResponse> getMyPurchases(
            String currentUserEmail,
            int page,
            int size,
            String sortBy,
            String direction
    ) {
        User user = findUserByEmail(currentUserEmail);
        Pageable pageable = buildHistoryPageable(page, size, sortBy, direction);

        Page<PurchaseRequest> requests = purchaseRequestRepository
                .findByBuyer_IdAndStatusAndProduct_Status(
                        user.getId(),
                        PurchaseRequestStatus.ACCEPTED,
                        ProductStatus.SOLD,
                        pageable
                );

        return mapTransactionPage(requests);
    }

    // GET CURRENT USER'S COMPLETED SALES
    @Transactional(readOnly = true)
    public Page<TransactionHistoryResponse> getMySales(
            String currentUserEmail,
            int page,
            int size,
            String sortBy,
            String direction
    ) {
        User user = findUserByEmail(currentUserEmail);
        Pageable pageable = buildHistoryPageable(page, size, sortBy, direction);

        Page<PurchaseRequest> requests = purchaseRequestRepository
                .findByProduct_Seller_IdAndStatusAndProduct_Status(
                        user.getId(),
                        PurchaseRequestStatus.ACCEPTED,
                        ProductStatus.SOLD,
                        pageable
                );

        return mapTransactionPage(requests);
    }

    private Pageable buildHistoryPageable(int page, int size, String sortBy, String direction) {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }
        if (!List.of("updatedAt", "createdAt", "handoverVerifiedAt", "product.price").contains(sortBy)) {
            throw new IllegalArgumentException("Invalid sort field");
        }
        Sort.Direction sortDirection = Sort.Direction.fromString(direction);
        return PageRequest.of(page, size, Sort.by(sortDirection, sortBy));
    }

    private Page<TransactionHistoryResponse> mapTransactionPage(Page<PurchaseRequest> requests) {
        List<Long> productIds = requests.getContent().stream()
                .map(pr -> pr.getProduct().getId())
                .distinct()
                .toList();

        Map<Long, List<ProductImageResponse>> imagesByProductId = productIds.isEmpty()
                ? Collections.emptyMap()
                : productImageRepository.findByProductIdIn(productIds).stream()
                        .collect(Collectors.groupingBy(
                                img -> img.getProduct().getId(),
                                Collectors.mapping(this::mapToImageResponse, Collectors.toList())
                        ));

        return requests.map(pr -> mapToTransactionResponse(
                pr,
                imagesByProductId.getOrDefault(pr.getProduct().getId(), List.of())
        ));
    }

    private ProductImageResponse mapToImageResponse(ProductImage image) {
        Long productId = image.getProduct().getId();
        return new ProductImageResponse(
                image.getId(),
                image.getFileName(),
                image.getContentType(),
                "/api/products/" + productId + "/images/" + image.getId(),
                image.getUploadedAt()
        );
    }

    private TransactionHistoryResponse mapToTransactionResponse(
            PurchaseRequest pr,
            List<ProductImageResponse> images
    ) {
        Product product = pr.getProduct();
        LocalDateTime completedAt = pr.getHandoverVerifiedAt() != null
                ? pr.getHandoverVerifiedAt()
                : pr.getUpdatedAt();

        return new TransactionHistoryResponse(
                pr.getId(),
                pr.getStatus(),
                "COMPLETED",
                completedAt,
                pr.getCreatedAt(),
                product.getId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getCondition(),
                product.getStatus(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                images,
                pr.getBuyer().getId(),
                pr.getBuyer().getFullName(),
                product.getSeller().getId(),
                product.getSeller().getFullName()
        );
    }

    // FIND USER BY EMAIL
    private User findUserByEmail(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));
    }

    // MAP USER ENTITY TO USER RESPONSE
    private UserResponse mapToUserResponse(User user) {

        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEmailVerified(),
                user.getProfileImageFile() != null && !user.getProfileImageFile().isBlank(),
                user.getProfileImageUpdatedAt(),
                user.getCreatedAt()
        );
    }

    @Transactional
    public UserResponse uploadProfileImage(String currentUserEmail, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an image file");
        }
        if (file.getSize() > MAX_PROFILE_IMAGE_BYTES) {
            throw new IllegalArgumentException("Profile image must be 2 MB or smaller");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Only JPEG, PNG, and WEBP images are allowed");
        }

        String detectedType = detectImageType(file);
        if (detectedType == null || !ALLOWED_IMAGE_TYPES.contains(detectedType)) {
            throw new IllegalArgumentException("Invalid or unsupported image file");
        }

        String extension = switch (detectedType) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> throw new IllegalArgumentException("Unsupported image type");
        };

        User user = findUserByEmail(currentUserEmail);
        String oldFileName = user.getProfileImageFile();
        String newFileName = UUID.randomUUID() + extension;

        try {
            Files.createDirectories(profileUploadDirectory);
            Path destination = profileUploadDirectory.resolve(newFileName).normalize();
            if (!destination.startsWith(profileUploadDirectory)) {
                throw new IllegalArgumentException("Invalid file path");
            }

            Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);

            user.setProfileImageFile(newFileName);
            user.setProfileImageContentType(detectedType);
            user.setProfileImageUpdatedAt(LocalDateTime.now());
            User saved = userRepository.save(user);

            if (oldFileName != null && !oldFileName.isBlank() && !oldFileName.equals(newFileName)) {
                Path oldPath = profileUploadDirectory.resolve(oldFileName).normalize();
                if (oldPath.startsWith(profileUploadDirectory)) {
                    Files.deleteIfExists(oldPath);
                }
            }

            return mapToUserResponse(saved);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store profile image", ex);
        }
    }

    @Transactional
    public UserResponse deleteProfileImage(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        String existingFile = user.getProfileImageFile();

        if (existingFile != null && !existingFile.isBlank()) {
            try {
                Path target = profileUploadDirectory.resolve(existingFile).normalize();
                if (target.startsWith(profileUploadDirectory)) {
                    Files.deleteIfExists(target);
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Could not delete profile image", ex);
            }
        }

        user.setProfileImageFile(null);
        user.setProfileImageContentType(null);
        user.setProfileImageUpdatedAt(null);
        return mapToUserResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public ProfileImageData getProfileImage(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile image not found"));

        if (user.getProfileImageFile() == null || user.getProfileImageFile().isBlank()) {
            throw new ResourceNotFoundException("Profile image not found");
        }

        Path path = profileUploadDirectory.resolve(user.getProfileImageFile()).normalize();
        if (!path.startsWith(profileUploadDirectory) || !Files.exists(path) || !Files.isReadable(path)) {
            throw new ResourceNotFoundException("Profile image not found");
        }

        String contentType = user.getProfileImageContentType() != null
                ? user.getProfileImageContentType()
                : "application/octet-stream";

        return new ProfileImageData(path, contentType);
    }

    @Transactional(readOnly = true)
    public PublicProfileResponse getPublicProfile(Long userId) {
        User user = findActivePublicUser(userId);
        RatingSummaryResponse summary = reviewService.getRatingSummary(userId);

        long completedSales = purchaseRequestRepository.countByProduct_Seller_IdAndStatusAndProduct_Status(
                userId,
                PurchaseRequestStatus.ACCEPTED,
                ProductStatus.SOLD
        );
        long completedPurchases = purchaseRequestRepository.countByBuyer_IdAndStatusAndProduct_Status(
                userId,
                PurchaseRequestStatus.ACCEPTED,
                ProductStatus.SOLD
        );
        long activeListings = productRepository.countBySellerIdAndStatusAndRemovedByAdminFalse(
                userId,
                ProductStatus.AVAILABLE
        );

        return new PublicProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getProfileImageFile() != null && !user.getProfileImageFile().isBlank(),
                user.getProfileImageUpdatedAt(),
                user.getCreatedAt(),
                summary.buyerRating(),
                summary.buyerReviewCount(),
                summary.sellerRating(),
                summary.sellerReviewCount(),
                completedSales,
                completedPurchases,
                activeListings
        );
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getPublicProducts(Long userId, int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }

        findActivePublicUser(userId);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        return productRepository
                .findBySellerIdAndStatusAndRemovedByAdminFalse(userId, ProductStatus.AVAILABLE, pageable)
                .map(this::mapToProductResponse);
    }

    private User findActivePublicUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getRole() == UserRole.ADMIN || user.isBlocked()) {
            throw new ResourceNotFoundException("User not found");
        }
        return user;
    }

    private String detectImageType(MultipartFile file) {
        byte[] header = new byte[12];
        try (InputStream in = file.getInputStream()) {
            int read = in.read(header);
            if (read < 4) {
                return null;
            }
            // JPEG: FF D8 FF
            if ((header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
                return "image/jpeg";
            }
            // PNG: 89 50 4E 47 0D 0A 1A 0A
            if (read >= 8
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 0x50
                    && header[2] == 0x4E
                    && header[3] == 0x47
                    && header[4] == 0x0D
                    && header[5] == 0x0A
                    && header[6] == 0x1A
                    && header[7] == 0x0A) {
                return "image/png";
            }
            // WEBP: RIFF....WEBP
            if (read >= 12
                    && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
                return "image/webp";
            }
            return null;
        } catch (IOException ex) {
            return null;
        }
    }

    public record ProfileImageData(Path path, String contentType) {
    }

    // MAP PRODUCT ENTITY TO PRODUCT RESPONSE
    private ProductResponse mapToProductResponse(Product product) {

        return new ProductResponse(
                product.getId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getCondition(),
                product.getStatus(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getSeller().getId(),
                product.getSeller().getFullName(),
                product.getCreatedAt()
        );
    }
}
