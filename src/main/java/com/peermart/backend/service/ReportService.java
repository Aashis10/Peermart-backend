package com.peermart.backend.service;

import com.peermart.backend.dto.request.CreateReportRequest;
import com.peermart.backend.dto.response.ReportResponse;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.Report;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.ReportReason;
import com.peermart.backend.entity.enums.ReportStatus;
import com.peermart.backend.entity.enums.ReportType;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.ReportRepository;
import com.peermart.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
public class ReportService {

    private static final int DAILY_REPORT_LIMIT = 5;

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public ReportService(
            ReportRepository reportRepository,
            UserRepository userRepository,
            ProductRepository productRepository
    ) {
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public ReportResponse createReport(CreateReportRequest request, String currentUserEmail) {
        User reporter = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        long recentCount = reportRepository.countByReporter_IdAndCreatedAtAfter(
                reporter.getId(),
                LocalDateTime.now().minusHours(24)
        );
        if (recentCount >= DAILY_REPORT_LIMIT) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "You have reached the daily report limit. Please try again tomorrow."
            );
        }

        String trimmedDescription = request.description() != null ? request.description().trim() : null;
        String trimmedReference = (request.reference() != null && !request.reference().isBlank())
                ? request.reference().trim()
                : null;

        String targetLabel = null;
        Long targetId = request.targetId();

        if (request.type() == ReportType.GENERAL) {
            targetId = null;
            if (trimmedDescription == null || trimmedDescription.length() < 10) {
                throw new IllegalArgumentException("Description must be at least 10 characters");
            }
        } else {
            if (request.reason() == ReportReason.OTHER
                    && (trimmedDescription == null || trimmedDescription.isBlank())) {
                throw new IllegalArgumentException("Description is required when reason is OTHER");
            }
            if (targetId == null) {
                throw new IllegalArgumentException("Target ID is required");
            }

            if (request.type() == ReportType.PRODUCT) {
                Product product = productRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
                if (product.isRemovedByAdmin()) {
                    throw new ResourceNotFoundException("Product not found");
                }
                if (product.getSeller().getId().equals(reporter.getId())) {
                    throw new IllegalArgumentException("You cannot report your own product");
                }
                targetLabel = product.getTitle();
            } else {
                User targetUser = userRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("User not found"));
                if (targetUser.getId().equals(reporter.getId())) {
                    throw new IllegalArgumentException("You cannot report yourself");
                }
                targetLabel = targetUser.getFullName();
            }

            boolean alreadyOpen = reportRepository.existsByReporter_IdAndTypeAndTargetIdAndStatus(
                    reporter.getId(),
                    request.type(),
                    targetId,
                    ReportStatus.OPEN
            );
            if (alreadyOpen) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "You already have an open report for this item"
                );
            }
        }

        Report report = new Report();
        report.setReporter(reporter);
        report.setType(request.type());
        report.setTargetId(targetId);
        report.setReason(request.reason());
        report.setDescription(trimmedDescription);
        report.setReference(trimmedReference);
        report.setStatus(ReportStatus.OPEN);

        Report saved = reportRepository.save(report);
        return mapToResponse(saved, targetLabel);
    }

    public ReportResponse mapToResponse(Report report, String targetLabel) {
        return new ReportResponse(
                report.getId(),
                report.getReporter().getId(),
                report.getReporter().getFullName(),
                report.getReporter().getEmail(),
                report.getType(),
                report.getTargetId(),
                targetLabel,
                report.getReason(),
                report.getDescription(),
                report.getReference(),
                report.getStatus(),
                report.getAdminNote(),
                report.getCreatedAt(),
                report.getResolvedAt(),
                report.getResolvedBy() != null ? report.getResolvedBy().getId() : null,
                report.getResolvedBy() != null ? report.getResolvedBy().getFullName() : null
        );
    }
}
