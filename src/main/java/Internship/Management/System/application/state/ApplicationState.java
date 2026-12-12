package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationStatus;

public abstract class ApplicationState {
    public enum Event { ACCEPT, REJECT, CONFIRM, APPROVE, UNIVERSITY_REJECT, WITHDRAW, ARCHIVE }

    public abstract ApplicationStatus status();

    public ApplicationStatus handle(Event event, String reason) {
        throw new ApplicationException(ApplicationException.Kind.CONFLICT,
                "That action is unavailable for the current application status.");
    }

    public static ApplicationState forStatus(ApplicationStatus status) {
        return switch (status) {
            case PENDING -> new PendingState();
            case ACCEPTED -> new AcceptedState();
            case STUDENT_CONFIRMED -> new StudentConfirmedState();
            default -> new TerminalState(status);
        };
    }
}
