package com.peermart.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminRemoveProductRequest(
        @NotBlank(message = "Removal reason is required")
        @Size(max = 500, message = "Removal reason cannot exceed 500 characters")
        String reason
) {
}
