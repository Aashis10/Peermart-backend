package com.peermart.backend.dto.request;

import com.peermart.backend.entity.enums.ReportReason;
import com.peermart.backend.entity.enums.ReportType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(
        @NotNull(message = "Report type is required")
        ReportType type,

        Long targetId,

        @NotNull(message = "Report reason is required")
        ReportReason reason,

        @Size(max = 1000, message = "Description cannot exceed 1000 characters")
        String description,

        @Size(max = 255, message = "Reference cannot exceed 255 characters")
        String reference
) {
}
