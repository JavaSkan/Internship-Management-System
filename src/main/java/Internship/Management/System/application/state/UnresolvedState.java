package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationStatus;

public abstract class UnresolvedState extends ApplicationState {
    @Override
    public ApplicationStatus handle(Event event, String reason) {
        return switch (event) {
            case WITHDRAW -> ApplicationStatus.WITHDRAWN;
            case ARCHIVE -> ApplicationStatus.CANCELLED;
            default -> super.handle(event, reason);
        };
    }
}
