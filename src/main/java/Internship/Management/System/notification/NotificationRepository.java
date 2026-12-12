package Internship.Management.System.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByRecipient_UserId(UUID userId);

    Optional<Notification> findByNotificationIdAndRecipient_UserId(Long notificationId, UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from Notification notification where notification.recipient.userId = :recipientId")
    int deleteOwnedNotifications(@Param("recipientId") UUID recipientId);
}
