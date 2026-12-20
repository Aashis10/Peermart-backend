package com.peermart.backend.dto.request;

import jakarta.validation.constraints.Size;

public record AdminReportNoteRequest(
        @Size(max = 1000, message = "Admin note cannot exceed 1000 characters")
        String adminNote
) {
}
