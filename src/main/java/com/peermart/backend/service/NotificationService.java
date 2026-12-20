package com.peermart.backend.service;

import com.peermart.backend.dto.response.MessageResponse;
import com.peermart.backend.dto.response.NotificationResponse;
import com.peermart.backend.dto.response.UnreadCountResponse;
import com.peermart.backend.entity.Notification;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.NotificationType;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.NotificationRepository;
import com.peermart.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    /**
     * Creates an in-app notification if an identical event notification does not already exist.
     *
     * @return true if a new notification was created, false if deduplicated
     */
    @Transactional
    public boolean createNotification(
            User recipient,
            String title,
            String message,
            NotificationType type,
            Long relatedEntityId,
            String relatedEntityType
    ) {
        if (relatedEntityId != null && relatedEntityType != null) {
            boolean exists = notificationRepository
                    .existsByRecipient_IdAndNotificationTypeAndRelatedEntityTypeAndRelatedEntityId(
                            recipient.getId(),
                            type,
                            relatedEntityType,
                            relatedEntityId
                    );
            if (exists) {
                return false;
            }
        }

        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setNotificationType(type);
        notification.setRead(false);
        notification.setRelatedEntityId(relatedEntityId);
        notification.setRelatedEntityType(relatedEntityType);

        notificationRepository.save(notification);
        return true;
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(String currentUserEmail, int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }

        User user = findUserByEmail(currentUserEmail);
        Pageable pageable = PageRequest.of(page, size);

        return notificationRepository
                .findByRecipient_IdOrderByCreatedAtDesc(user.getId(), pageable)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        long count = notificationRepository.countByRecipient_IdAndIsReadFalse(user.getId());
        return new UnreadCountResponse(count);
    }

    @Transactional
    public NotificationResponse markAsRead(Long notificationId, String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        Notification notification = findOwnedNotification(notificationId, user.getId());

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }

        return mapToResponse(notification);
    }

    @Transactional
    public MessageResponse markAllAsRead(String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        int updated = notificationRepository.markAllAsReadByRecipientId(user.getId());
        return new MessageResponse("Marked " + updated + " notifications as read");
    }

    @Transactional
    public void deleteNotification(Long notificationId, String currentUserEmail) {
        User user = findUserByEmail(currentUserEmail);
        Notification notification = findOwnedNotification(notificationId, user.getId());
        notificationRepository.delete(notification);
    }

    private Notification findOwnedNotification(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));

        if (!notification.getRecipient().getId().equals(userId)) {
            throw new AccessDeniedException("You are not authorized to access this notification");
        }

        return notification;
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private NotificationResponse mapToResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getNotificationType(),
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getRelatedEntityId(),
                notification.getRelatedEntityType()
        );
    }
}
