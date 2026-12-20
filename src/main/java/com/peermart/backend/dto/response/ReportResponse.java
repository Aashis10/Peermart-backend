package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.ReportReason;
import com.peermart.backend.entity.enums.ReportStatus;
import com.peermart.backend.entity.enums.ReportType;

import java.time.LocalDateTime;

public record ReportResponse(
        Long id,
        Long reporterId,
        String reporterName,
        String reporterEmail,
        ReportType type,
        Long targetId,
        String targetLabel,
        ReportReason reason,
        String description,
        String reference,
        ReportStatus status,
        String adminNote,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt,
        Long resolvedById,
        String resolvedByName
) {
}
