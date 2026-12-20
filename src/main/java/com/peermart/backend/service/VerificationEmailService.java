package com.peermart.backend.service;

import com.peermart.backend.event.VerificationEmailEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Handles sending account verification emails after registration/resend transactions commit.
 */
@Service
public class VerificationEmailService {

    private final EmailService emailService;
    private final String frontendUrl;
    private final long expirationHours;

    public VerificationEmailService(
            EmailService emailService,
            @Value("${app.frontend.url:http://localhost:5173}") String frontendUrl,
            @Value("${app.verification.token-expiration-hours:24}") long expirationHours
    ) {
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
        this.expirationHours = expirationHours;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleVerificationEmail(VerificationEmailEvent event) {
        String verificationLink = frontendUrl + "/verify-email?token=" + event.token();
        String safeName = emailService.escapeHtml(event.recipientName());
        String safeLink = emailService.escapeHtml(verificationLink);

        String html = """
                <!DOCTYPE html>
                <html>
                <body style="font-family: Arial, sans-serif; color: #1f2937; line-height: 1.6; max-width: 600px; margin: 0 auto; padding: 24px;">
                    <div style="border: 1px solid #e5e7eb; border-radius: 8px; padding: 24px; background-color: #ffffff;">
                        <h2 style="color: #111827; margin-top: 0;">Verify your PeerMart email</h2>
                        <p>Hi %s,</p>
                        <p>Thank you for registering on <strong>PeerMart</strong>. Please verify your email address to activate your account and access the marketplace.</p>
                        <p style="margin: 24px 0;">
                            <a href="%s" style="background-color: #2563eb; color: #ffffff; padding: 12px 24px; text-decoration: none; border-radius: 6px; font-weight: bold; display: inline-block;">
                                Verify Email Address
                            </a>
                        </p>
                        <p style="font-size: 14px; color: #4b5563;">Or copy and paste this link into your browser:</p>
                        <p style="font-size: 13px; color: #2563eb; word-break: break-all;">%s</p>
                        <p style="font-size: 13px; color: #6b7280;">This verification link will expire in %d hours. If you did not create an account, you can safely ignore this email.</p>
                    </div>
                </body>
                </html>
                """.formatted(safeName, safeLink, safeLink, expirationHours);

        emailService.sendHtmlEmail(
                event.recipientEmail(),
                "Verify your PeerMart account",
                html
        );
    }
}
