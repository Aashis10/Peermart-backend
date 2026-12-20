package com.peermart.backend.service;

import com.peermart.backend.dto.request.AdminRemoveProductRequest;
import com.peermart.backend.dto.request.AdminReportNoteRequest;
import com.peermart.backend.dto.request.AdminResolveReportRequest;
import com.peermart.backend.dto.request.CreateCategoryRequest;
import com.peermart.backend.dto.response.*;
import com.peermart.backend.entity.Category;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.PurchaseRequest;
import com.peermart.backend.entity.Report;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.*;
import com.peermart.backend.event.TransactionalEmailEvent;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.*;
import com.peermart.backend.repository.specification.AdminSpecification;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final PurchaseRequestRepository purchaseRequestRepository;
    private final ReportRepository reportRepository;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final ReportService reportService;

    public AdminService(
            UserRepository userRepository,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            PurchaseRequestRepository purchaseRequestRepository,
            ReportRepository reportRepository,
            NotificationService notificationService,
            ApplicationEventPublisher eventPublisher,
            ReportService reportService
    ) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.reportRepository = reportRepository;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.reportService = reportService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse getDashboard() {
        long totalUsers = userRepository.count();
        long verifiedUsers = userRepository.countByEmailVerifiedTrue();
        long unverifiedUsers = userRepository.countByEmailVerifiedFalse();
        long blockedUsers = userRepository.countByBlockedTrue();
        long newUsersLast7Days = userRepository.countByCreatedAtAfter(LocalDateTime.now().minusDays(7));

        long availableProducts = productRepository.countByStatusAndRemovedByAdminFalse(ProductStatus.AVAILABLE);
        long reservedProducts = productRepository.countByStatusAndRemovedByAdminFalse(ProductStatus.RESERVED);
        long requiresReviewProducts = productRepository.countByStatusAndRemovedByAdminFalse(ProductStatus.REQUIRES_REVIEW);
        long soldProducts = productRepository.countByStatusAndRemovedByAdminFalse(ProductStatus.SOLD);
        long removedProducts = productRepository.countByRemovedByAdminTrue();

        long pendingRequests = purchaseRequestRepository.countByStatus(PurchaseRequestStatus.PENDING);
        long acceptedRequests = purchaseRequestRepository.countByStatus(PurchaseRequestStatus.ACCEPTED);
        long rejectedRequests = purchaseRequestRepository.countByStatus(PurchaseRequestStatus.REJECTED);
        long completedSales = purchaseRequestRepository.countByStatusAndProduct_Status(
                PurchaseRequestStatus.ACCEPTED,
                ProductStatus.SOLD
        );

        long openReports = reportRepository.countByStatus(ReportStatus.OPEN);

        return new AdminDashboardResponse(
                totalUsers,
                verifiedUsers,
                unverifiedUsers,
                blockedUsers,
                newUsersLast7Days,
                availableProducts,
                reservedProducts,
                requiresReviewProducts,
                soldProducts,
                removedProducts,
                pendingRequests,
                acceptedRequests,
                rejectedRequests,
                completedSales,
                openReports
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> getUsers(
            String search,
            UserRole role,
            Boolean blocked,
            Boolean verified,
            int page,
            int size
    ) {
        Pageable pageable = buildPageable(page, size);
        return userRepository.findAll(
                        AdminSpecification.filterUsers(search, role, blocked, verified),
                        pageable
                )
                .map(this::mapUser);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return mapUser(user);
    }

    @Transactional
    public AdminUserResponse blockUser(Long userId, String adminEmail) {
        User admin = findUserByEmail(adminEmail);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (target.getId().equals(admin.getId())) {
            throw new IllegalArgumentException("You cannot block your own account");
        }
        if (target.getRole() == UserRole.ADMIN) {
            throw new IllegalArgumentException("You cannot block another admin account");
        }

        target.setBlocked(true);
        return mapUser(userRepository.save(target));
    }

    @Transactional
    public AdminUserResponse unblockUser(Long userId) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        target.setBlocked(false);
        return mapUser(userRepository.save(target));
    }

    @Transactional(readOnly = true)
    public Page<AdminProductResponse> getProducts(
            String search,
            ProductStatus status,
            Boolean removed,
            int page,
            int size
    ) {
        Pageable pageable = buildPageable(page, size);
        return productRepository.findAll(
                        AdminSpecification.filterProducts(search, status, removed),
                        pageable
                )
                .map(this::mapProduct);
    }

    @Transactional
    public AdminProductResponse removeProduct(Long productId, AdminRemoveProductRequest request) {
        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        if (product.getStatus() != ProductStatus.AVAILABLE
                && product.getStatus() != ProductStatus.REQUIRES_REVIEW) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only AVAILABLE or REQUIRES_REVIEW products can be removed"
            );
        }

        product.setRemovedByAdmin(true);
        product.setRemovalReason(request.reason().trim());
        Product savedProduct = productRepository.save(product);

        List<PurchaseRequest> pendingRequests = purchaseRequestRepository.findByProduct_IdAndStatus(
                product.getId(),
                PurchaseRequestStatus.PENDING
        );

        for (PurchaseRequest pending : pendingRequests) {
            pending.setStatus(PurchaseRequestStatus.REJECTED);
            User buyer = pending.getBuyer();
            notificationService.createNotification(
                    buyer,
                    "Purchase Request Rejected",
                    "Your purchase request for \"" + product.getTitle()
                            + "\" was rejected because the listing was removed by moderation.",
                    NotificationType.PURCHASE_REQUEST_REJECTED,
                    pending.getId(),
                    "PURCHASE_REQUEST"
            );
            eventPublisher.publishEvent(new TransactionalEmailEvent(
                    buyer.getEmail(),
                    buyer.getFullName(),
                    "Update on your purchase request for " + product.getTitle(),
                    "Purchase Request Declined",
                    "Your purchase request for \"" + product.getTitle()
                            + "\" was rejected because the listing was removed by PeerMart moderation.",
                    "Browse Marketplace",
                    "/products"
            ));
        }
        purchaseRequestRepository.saveAll(pendingRequests);

        return mapProduct(savedProduct);
    }

    @Transactional
    public AdminProductResponse restoreProduct(Long productId) {
        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        product.setRemovedByAdmin(false);
        product.setRemovalReason(null);
        return mapProduct(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public List<AdminCategoryResponse> getCategories() {
        List<Category> categories = categoryRepository.findAll();
        List<AdminCategoryResponse> result = new ArrayList<>();
        for (Category category : categories) {
            long productCount = productRepository.countByCategory_Id(category.getId());
            result.add(new AdminCategoryResponse(
                    category.getId(),
                    category.getName(),
                    category.getDescription(),
                    productCount,
                    category.getCreatedAt()
            ));
        }
        return result;
    }

    @Transactional
    public AdminCategoryResponse updateCategory(Long id, CreateCategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        String trimmedName = request.name().trim();
        if (!category.getName().equalsIgnoreCase(trimmedName)
                && categoryRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category name already exists");
        }

        category.setName(trimmedName);
        category.setDescription(request.description());
        Category saved = categoryRepository.save(category);
        long productCount = productRepository.countByCategory_Id(saved.getId());

        return new AdminCategoryResponse(
                saved.getId(),
                saved.getName(),
                saved.getDescription(),
                productCount,
                saved.getCreatedAt()
        );
    }

    @Transactional
    public void deleteCategory(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        long productCount = productRepository.countByCategory_Id(id);
        if (productCount > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot delete category because " + productCount + " product(s) use it"
            );
        }

        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public Page<ReportResponse> getReports(
            ReportStatus status,
            ReportType type,
            int page,
            int size
    ) {
        Pageable pageable = buildPageable(page, size);
        return reportRepository.findAll(
                        AdminSpecification.filterReports(status, type),
                        pageable
                )
                .map(report -> reportService.mapToResponse(report, resolveTargetLabel(report)));
    }

    @Transactional
    public ReportResponse resolveReport(
            Long reportId,
            AdminResolveReportRequest request,
            String adminEmail
    ) {
        User admin = findUserByEmail(adminEmail);
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));

        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only OPEN reports can be resolved");
        }

        AdminReportAction action = request != null && request.action() != null
                ? request.action()
                : AdminReportAction.NONE;

        if (action == AdminReportAction.REMOVE_LISTING) {
            if (report.getType() != ReportType.PRODUCT) {
                throw new IllegalArgumentException("REMOVE_LISTING action applies only to PRODUCT reports");
            }
            String reason = (request.adminNote() != null && !request.adminNote().isBlank())
                    ? request.adminNote().trim()
                    : "Removed following moderation report";
            removeProduct(report.getTargetId(), new AdminRemoveProductRequest(reason));
        } else if (action == AdminReportAction.BLOCK_USER) {
            if (report.getType() == ReportType.GENERAL) {
                throw new IllegalArgumentException("BLOCK_USER action is not allowed for GENERAL reports");
            }
            Long userIdToBlock;
            if (report.getType() == ReportType.USER) {
                userIdToBlock = report.getTargetId();
            } else {
                Product product = productRepository.findById(report.getTargetId())
                        .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
                userIdToBlock = product.getSeller().getId();
            }
            blockUser(userIdToBlock, adminEmail);
        }

        report.setStatus(ReportStatus.RESOLVED);
        report.setAdminNote(request != null && request.adminNote() != null ? request.adminNote().trim() : null);
        report.setResolvedAt(LocalDateTime.now());
        report.setResolvedBy(admin);

        Report saved = reportRepository.save(report);
        return reportService.mapToResponse(saved, resolveTargetLabel(saved));
    }

    @Transactional
    public ReportResponse dismissReport(
            Long reportId,
            AdminReportNoteRequest request,
            String adminEmail
    ) {
        User admin = findUserByEmail(adminEmail);
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));

        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only OPEN reports can be dismissed");
        }

        report.setStatus(ReportStatus.DISMISSED);
        report.setAdminNote(request != null && request.adminNote() != null ? request.adminNote().trim() : null);
        report.setResolvedAt(LocalDateTime.now());
        report.setResolvedBy(admin);

        Report saved = reportRepository.save(report);
        return reportService.mapToResponse(saved, resolveTargetLabel(saved));
    }

    private String resolveTargetLabel(Report report) {
        if (report.getType() == ReportType.GENERAL || report.getTargetId() == null) {
            return null;
        }
        if (report.getType() == ReportType.PRODUCT) {
            return productRepository.findById(report.getTargetId())
                    .map(Product::getTitle)
                    .orElse("Deleted Product #" + report.getTargetId());
        }
        return userRepository.findById(report.getTargetId())
                .map(User::getFullName)
                .orElse("User #" + report.getTargetId());
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private AdminUserResponse mapUser(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEmailVerified(),
                user.isBlocked(),
                user.getCreatedAt()
        );
    }

    private AdminProductResponse mapProduct(Product product) {
        return new AdminProductResponse(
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
                product.isRemovedByAdmin(),
                product.getRemovalReason(),
                product.getCreatedAt()
        );
    }
}
