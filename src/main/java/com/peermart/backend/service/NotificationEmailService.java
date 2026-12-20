package com.peermart.backend.service;

import com.peermart.backend.event.TransactionalEmailEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends transactional notification emails asynchronously after database transactions commit.
 */
@Service
public class NotificationEmailService {

    private final EmailService emailService;
    private final String frontendUrl;

    public NotificationEmailService(
            EmailService emailService,
            @Value("${app.frontend.url:http://localhost:5173}") String frontendUrl
    ) {
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleTransactionalEmail(TransactionalEmailEvent event) {
        String safeName = emailService.escapeHtml(event.recipientName());
        String safeHeading = emailService.escapeHtml(event.heading());
        String safeBody = emailService.escapeHtml(event.bodyText());

        String ctaBlock = "";
        if (event.ctaText() != null && !event.ctaText().isBlank()
                && event.ctaPath() != null && !event.ctaPath().isBlank()) {
            String fullUrl = frontendUrl + event.ctaPath();
            String safeUrl = emailService.escapeHtml(fullUrl);
            String safeCta = emailService.escapeHtml(event.ctaText());
            ctaBlock = """
                    <p style="margin: 24px 0;">
                        <a href="%s" style="background-color: #2563eb; color: #ffffff; padding: 12px 24px; text-decoration: none; border-radius: 6px; font-weight: bold; display: inline-block;">
                            %s
                        </a>
                    </p>
                    """.formatted(safeUrl, safeCta);
        }

        String html = """
                <!DOCTYPE html>
                <html>
                <body style="font-family: Arial, sans-serif; color: #1f2937; line-height: 1.6; max-width: 600px; margin: 0 auto; padding: 24px;">
                    <div style="border: 1px solid #e5e7eb; border-radius: 8px; padding: 24px; background-color: #ffffff;">
                        <h2 style="color: #111827; margin-top: 0;">%s</h2>
                        <p>Hi %s,</p>
                        <p>%s</p>
                        %s
                        <hr style="border: none; border-top: 1px solid #e5e7eb; margin: 24px 0;" />
                        <p style="font-size: 12px; color: #6b7280; margin-bottom: 0;">
                            This is an automated notification from PeerMart.
                        </p>
                    </div>
                </body>
                </html>
                """.formatted(safeHeading, safeName, safeBody, ctaBlock);

        emailService.sendHtmlEmail(
                event.recipientEmail(),
                event.subject(),
                html
        );
    }
}
