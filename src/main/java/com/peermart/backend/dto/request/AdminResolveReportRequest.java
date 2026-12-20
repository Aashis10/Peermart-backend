package com.peermart.backend.dto.request;

import com.peermart.backend.entity.enums.AdminReportAction;
import jakarta.validation.constraints.Size;

public record AdminResolveReportRequest(
        @Size(max = 1000, message = "Admin note cannot exceed 1000 characters")
        String adminNote,

        AdminReportAction action
) {
}
