package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationStatus;

public final class TerminalState extends ApplicationState {
    private final ApplicationStatus finalStatus;

    TerminalState(ApplicationStatus finalStatus) {
        this.finalStatus = finalStatus;
    }

    @Override
    public ApplicationStatus status() { return finalStatus; }
}
