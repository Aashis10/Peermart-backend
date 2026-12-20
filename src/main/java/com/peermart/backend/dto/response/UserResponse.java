package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.UserRole;
import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        UserRole role,
        boolean emailVerified,
        boolean hasProfileImage,
        LocalDateTime profileImageUpdatedAt,
        LocalDateTime createdAt
) {
}
