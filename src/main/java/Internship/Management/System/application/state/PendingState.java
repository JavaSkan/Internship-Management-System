package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationStatus;

public final class PendingState extends UnresolvedState {
    @Override
    public ApplicationStatus status() { return ApplicationStatus.PENDING; }

    @Override
    public ApplicationStatus handle(Event event, String reason) {
        return switch (event) {
            case ACCEPT -> ApplicationStatus.ACCEPTED;
            case REJECT -> ApplicationStatus.REJECTED;
            default -> super.handle(event, reason);
        };
    }
}
