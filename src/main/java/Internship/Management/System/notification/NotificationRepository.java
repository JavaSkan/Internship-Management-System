package Internship.Management.System.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByRecipient_UserId(UUID userId);

    Optional<Notification> findByNotificationIdAndRecipient_UserId(Long notificationId, UUID userId);
}
