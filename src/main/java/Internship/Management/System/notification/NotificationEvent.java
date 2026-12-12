package Internship.Management.System.notification;

/** Event literals used in the UML's notification calls. */
public enum NotificationEvent {
    REQUEST_SUBMITTED("New request"),
    VERIFICATION_DECIDED("Institutional verification decided"),
    SUCCESSION_REJECTED("Succession request rejected"),
    TRANSFER_COMPLETED("Administration transferred"),
    OFFER_PUBLISHED("New internship offer"),
    OFFER_ARCHIVED("Internship offer archived"),
    APPLICATION_WITHDRAWN("Application withdrawn"),
    ACCEPTED("Application accepted"),
    REJECTED("Application rejected"),
    STUDENT_CONFIRMED("Application confirmed by student"),
    APPROVED("Application approved by university"),
    UNIVERSITY_REJECTED("Application rejected by university"),
    INTERNSHIP_CANCELLED("Internship cancelled"),
    OFFERS_REASSIGNED("Internship offers assigned"),
    ACCOUNT_DELETION_EFFECT("Records updated after account deletion"),
    ORGANIZATION_CLOSED("Organization closed");

    private final String title;

    NotificationEvent(String title) {
        this.title = title;
    }

    String title() {
        return title;
    }
}
