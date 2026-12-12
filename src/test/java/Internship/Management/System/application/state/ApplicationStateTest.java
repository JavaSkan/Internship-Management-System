package Internship.Management.System.application.state;

import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationStatus;
import org.junit.jupiter.api.Test;

import static Internship.Management.System.application.ApplicationStatus.*;
import static Internship.Management.System.application.state.ApplicationState.Event.*;
import static org.junit.jupiter.api.Assertions.*;

class ApplicationStateTest {
    @Test
    void allUnresolvedStatesCanWithdrawOrBeCancelledOnArchive() {
        for (var status : new ApplicationStatus[]{PENDING, ACCEPTED, STUDENT_CONFIRMED}) {
            var state = ApplicationState.forStatus(status);
            assertEquals(status, state.status());
            assertEquals(WITHDRAWN, state.handle(WITHDRAW, null));
            assertEquals(CANCELLED, state.handle(ARCHIVE, null));
        }
    }

    @Test
    void terminalStatesRefuseEveryEvent() {
        for (var status : new ApplicationStatus[]{REJECTED, UNIVERSITY_REJECTED, APPROVED, CANCELLED, WITHDRAWN}) {
            var state = ApplicationState.forStatus(status);
            for (var event : ApplicationState.Event.values()) {
                assertThrows(ApplicationException.class, () -> state.handle(event, "Reason"));
            }
        }
    }

    @Test
    void bypassingRecruiterOrStudentDecisionIsRefused() {
        assertThrows(ApplicationException.class, () -> ApplicationState.forStatus(PENDING).handle(CONFIRM, null));
        assertThrows(ApplicationException.class, () -> ApplicationState.forStatus(ACCEPTED).handle(APPROVE, null));
        assertThrows(ApplicationException.class, () -> ApplicationState.forStatus(STUDENT_CONFIRMED).handle(UNIVERSITY_REJECT, " "));
    }
}
