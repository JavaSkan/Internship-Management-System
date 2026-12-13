package Internship.Management.System.notification;

import Internship.Management.System.account.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long notificationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private NotificationEvent event;

    @Column(nullable = false, columnDefinition = "text")
    private String message;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;
    @Column(name = "application_id")
    private Long applicationId;
    @Column(name = "offer_id")
    private Long offerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    protected Notification() {
    }

    Notification(User recipient, NotificationEvent event, String message, Long applicationId, Long offerId) {
        this.recipient = Objects.requireNonNull(recipient, "recipient");
        this.event = Objects.requireNonNull(event, "event");
        this.message = Objects.requireNonNull(message, "message");
        this.createdAt = Instant.now();
        this.applicationId = applicationId;
        this.offerId = offerId;
    }

    public Long getNotificationId() {
        return notificationId;
    }

    public String getTitle() {
        return event.title();
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    Long getApplicationId() {
        return applicationId;
    }

    Long getOfferId() {
        return offerId;
    }

    public Boolean getIsRead() {
        return readAt != null;
    }

    public void markAsRead() {
        if (readAt == null) readAt = Instant.now();
    }

    public Notification getDetails() {
        return this;
    }
}
