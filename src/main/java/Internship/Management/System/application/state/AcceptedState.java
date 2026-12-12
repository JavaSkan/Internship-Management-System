package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationStatus;

public final class AcceptedState extends UnresolvedState {
    @Override
    public ApplicationStatus status() { return ApplicationStatus.ACCEPTED; }

    @Override
    public ApplicationStatus handle(Event event, String reason) {
        return event == Event.CONFIRM ? ApplicationStatus.STUDENT_CONFIRMED : super.handle(event, reason);
    }
}
