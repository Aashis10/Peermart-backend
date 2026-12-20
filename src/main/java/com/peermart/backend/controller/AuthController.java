package com.peermart.backend.controller;

import com.peermart.backend.dto.request.LoginRequest;
import com.peermart.backend.dto.request.RegisterRequest;
import com.peermart.backend.dto.request.ResendVerificationRequest;
import com.peermart.backend.dto.response.AuthResponse;
import com.peermart.backend.dto.response.MessageResponse;
import com.peermart.backend.service.AuthService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(
            @Valid @RequestBody RegisterRequest request
    ) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request
    ) {
        return authService.login(request);
    }

    @PostMapping("/admin/login")
    public AuthResponse adminLogin(
            @Valid @RequestBody LoginRequest request
    ) {
        return authService.adminLogin(request);
    }

    @GetMapping("/verify-email")
    public MessageResponse verifyEmail(
            @RequestParam("token") String token
    ) {
        return authService.verifyEmail(token);
    }

    @PostMapping("/resend-verification")
    public MessageResponse resendVerification(
            @Valid @RequestBody ResendVerificationRequest request
    ) {
        return authService.resendVerificationEmail(request);
    }
}
