package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.Serializable;
import java.security.Principal;
import java.util.Objects;
import java.util.UUID;

/** UML session identity stored as the principal in Spring Security's HTTP session. */
public final class Session implements Principal, Serializable {
    private static final long serialVersionUID = 1L;
    private final UUID sessionId;
    private final UUID userId;
    private final AccessLevel access;
    private final AccountStatus accountStatus;

    Session(UUID sessionId, UUID userId, AccessLevel access) {
        this(sessionId, userId, access, null);
    }

    Session(UUID sessionId, UUID userId, AccessLevel access, AccountStatus accountStatus) {
        this.sessionId = Objects.requireNonNull(sessionId);
        this.userId = Objects.requireNonNull(userId);
        this.access = Objects.requireNonNull(access);
        this.accountStatus = accountStatus;
    }

    public UUID getSessionId() { return sessionId; }
    public UUID getUserId() { return userId; }
    public AccessLevel getAccess() { return access; }
    AccountStatus accountStatusAtLogin() { return accountStatus; }
    @Override public String getName() { return userId.toString(); }

    /** Terminate only the current request's authenticated session, using Spring logout. */
    public void terminate() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof Session current)
                || !sessionId.equals(current.sessionId)) {
            return;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request) {
            new SecurityContextLogoutHandler().logout(request.getRequest(), request.getResponse(), authentication);
        }
    }
}
