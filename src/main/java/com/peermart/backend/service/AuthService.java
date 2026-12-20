package com.peermart.backend.service;

import com.peermart.backend.dto.request.LoginRequest;
import com.peermart.backend.dto.request.RegisterRequest;
import com.peermart.backend.dto.request.ResendVerificationRequest;
import com.peermart.backend.dto.response.AuthResponse;
import com.peermart.backend.dto.response.MessageResponse;
import com.peermart.backend.entity.EmailVerificationToken;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.UserRole;
import com.peermart.backend.event.VerificationEmailEvent;
import com.peermart.backend.repository.EmailVerificationTokenRepository;
import com.peermart.backend.repository.UserRepository;
import com.peermart.backend.security.JwtService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;
    private final long tokenExpirationHours;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            EmailVerificationTokenRepository verificationTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ApplicationEventPublisher eventPublisher,
            @Value("${app.verification.token-expiration-hours:24}") long tokenExpirationHours
    ) {
        this.userRepository = userRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.eventPublisher = eventPublisher;
        this.tokenExpirationHours = tokenExpirationHours;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Email already registered"
            );
        }

        User user = new User();

        user.setFullName(request.fullName());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.USER);
        user.setEmailVerified(false);

        User savedUser = userRepository.save(user);

        String verificationToken = createAndSaveVerificationToken(savedUser);
        eventPublisher.publishEvent(new VerificationEmailEvent(
                savedUser.getEmail(),
                savedUser.getFullName(),
                verificationToken
        ));

        return createResponse(savedUser, null);
    }

    public AuthResponse login(LoginRequest request) {

        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"
                ));

        // Admins must sign in through /api/auth/admin/login.
        if (user.getRole() == UserRole.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid email or password"
            );
        }

        // Old users may have null passwords.
        if (user.getPassword() == null ||
                !passwordEncoder.matches(request.password(), user.getPassword())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid email or password"
            );
        }

        if (user.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your account has been suspended"
            );
        }

        if (!user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Please verify your email address before logging in"
            );
        }

        String token = jwtService.generateToken(user.getEmail());

        return createResponse(user, token);
    }

    public AuthResponse adminLogin(LoginRequest request) {

        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"
                ));

        if (user.getRole() != UserRole.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid email or password"
            );
        }

        if (user.getPassword() == null ||
                !passwordEncoder.matches(request.password(), user.getPassword())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid email or password"
            );
        }

        if (user.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your account has been suspended"
            );
        }

        String token = jwtService.generateToken(user.getEmail());

        return createResponse(user, token);
    }

    @Transactional
    public MessageResponse verifyEmail(String token) {

        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Verification token is required"
            );
        }

        EmailVerificationToken verificationToken = verificationTokenRepository.findByToken(token.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Invalid verification token"
                ));

        if (verificationToken.isUsed()) {
            if (verificationToken.getUser().isEmailVerified()) {
                return new MessageResponse("Email is already verified. You can now log in.");
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Verification token has already been used"
            );
        }

        if (LocalDateTime.now().isAfter(verificationToken.getExpiresAt())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Verification token has expired"
            );
        }

        User user = verificationToken.getUser();
        user.setEmailVerified(true);
        verificationToken.setUsed(true);

        userRepository.save(user);
        verificationTokenRepository.save(verificationToken);

        return new MessageResponse("Email verified successfully. You can now log in.");
    }

    @Transactional
    public MessageResponse resendVerificationEmail(ResendVerificationRequest request) {

        User user = userRepository.findByEmail(request.email()).orElse(null);
        if (user == null) {
            return new MessageResponse(
                    "If an unverified account exists for that email, a verification link has been sent."
            );
        }

        if (user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Email is already verified"
            );
        }

        List<EmailVerificationToken> activeTokens =
                verificationTokenRepository.findByUser_IdAndUsedFalse(user.getId());

        LocalDateTime cooldownThreshold = LocalDateTime.now().minusSeconds(60);
        boolean sentRecently = activeTokens.stream()
                .anyMatch(t -> t.getCreatedAt() != null && t.getCreatedAt().isAfter(cooldownThreshold));
        if (sentRecently) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait 60 seconds before requesting another verification email"
            );
        }

        for (EmailVerificationToken activeToken : activeTokens) {
            activeToken.setUsed(true);
        }
        verificationTokenRepository.saveAll(activeTokens);

        String newToken = createAndSaveVerificationToken(user);
        eventPublisher.publishEvent(new VerificationEmailEvent(
                user.getEmail(),
                user.getFullName(),
                newToken
        ));

        return new MessageResponse("Verification email sent successfully");
    }

    private String createAndSaveVerificationToken(User user) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String tokenValue = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        EmailVerificationToken verificationToken = new EmailVerificationToken();
        verificationToken.setToken(tokenValue);
        verificationToken.setUser(user);
        verificationToken.setExpiresAt(LocalDateTime.now().plusHours(tokenExpirationHours));
        verificationToken.setUsed(false);

        verificationTokenRepository.save(verificationToken);
        return tokenValue;
    }

    private AuthResponse createResponse(User user, String token) {

        return new AuthResponse(
                token,
                token != null ? "Bearer" : null,
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEmailVerified()
        );
    }
}
