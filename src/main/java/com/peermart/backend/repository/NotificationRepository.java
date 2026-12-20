package com.peermart.backend.repository;

import com.peermart.backend.entity.Notification;
import com.peermart.backend.entity.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipient_IdOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    long countByRecipient_IdAndIsReadFalse(Long recipientId);

    boolean existsByRecipient_IdAndNotificationTypeAndRelatedEntityTypeAndRelatedEntityId(
            Long recipientId,
            NotificationType notificationType,
            String relatedEntityType,
            Long relatedEntityId
    );

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.recipient.id = :recipientId AND n.isRead = false")
    int markAllAsReadByRecipientId(@Param("recipientId") Long recipientId);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.isRead = true
            WHERE n.recipient.id = :recipientId
              AND n.notificationType = :notificationType
              AND n.relatedEntityType = :relatedEntityType
              AND n.relatedEntityId IN :relatedEntityIds
              AND n.isRead = false
            """)
    int markRelatedNotificationsAsRead(
            @Param("recipientId") Long recipientId,
            @Param("notificationType") NotificationType notificationType,
            @Param("relatedEntityType") String relatedEntityType,
            @Param("relatedEntityIds") java.util.List<Long> relatedEntityIds
    );
}
