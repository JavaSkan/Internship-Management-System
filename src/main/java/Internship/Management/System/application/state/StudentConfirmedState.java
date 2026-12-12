package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationStatus;

public final class StudentConfirmedState extends UnresolvedState {
    @Override
    public ApplicationStatus status() { return ApplicationStatus.STUDENT_CONFIRMED; }

    @Override
    public ApplicationStatus handle(Event event, String reason) {
        return switch (event) {
            case APPROVE -> ApplicationStatus.APPROVED;
            case UNIVERSITY_REJECT -> reject(reason);
            default -> super.handle(event, reason);
        };
    }

    private ApplicationStatus reject(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApplicationException(ApplicationException.Kind.INVALID, "Enter a reason for rejecting the application.");
        }
        return ApplicationStatus.UNIVERSITY_REJECTED;
    }
}
