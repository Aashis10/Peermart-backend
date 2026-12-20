package com.peermart.backend.dto.response;

import com.peermart.backend.entity.enums.UserRole;

public record AuthResponse(
        String token,
        String tokenType,
        Long userId,
        String fullName,
        String email,
        UserRole role,
        boolean emailVerified
) {}