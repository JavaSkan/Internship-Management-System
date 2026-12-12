package Internship.Management.System.account.registration;
import Internship.Management.System.account.User;
import java.util.Objects;
/** UML's request-recorded plus responsible-administrator response. Internal only. */
public record RecordedRequest<T>(T request, User recipient) {
    public RecordedRequest { Objects.requireNonNull(request); Objects.requireNonNull(recipient); }
}
