package Internship.Management.System.account;

import Internship.Management.System.notification.Notification;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** M1 succession snapshot; contains an existing hash, never a plaintext password. */
public record PromotionData(UUID userId, ProfileData profile, String passwordHash,
                            LocalDateTime createdAt, Boolean emailVerified, List<Notification> notifications) {
    public PromotionData {
        notifications = List.copyOf(notifications);
    }
    @Override
    public String toString() {
        return "PromotionData[credentials and personal data redacted]";
    }
}
