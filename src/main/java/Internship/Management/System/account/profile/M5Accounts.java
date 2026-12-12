package Internship.Management.System.account.profile;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class M5Accounts {
    private final ObjectProvider<CurrentAccount> accounts;

    public M5Accounts(ObjectProvider<CurrentAccount> accounts) {
        this.accounts = accounts;
    }

    public CurrentAccount.Actor requireActive(java.security.Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return requireAdapter(accounts).requireActive(principal);
    }

    public static <T> T requireAdapter(ObjectProvider<T> provider) {
        T adapter = provider.getIfAvailable();
        if (adapter == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Required IMS component is unavailable");
        }
        return adapter;
    }

    public static void requireRole(CurrentAccount.Actor actor, CurrentAccount.Role role) {
        if (actor.role() != role) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}
