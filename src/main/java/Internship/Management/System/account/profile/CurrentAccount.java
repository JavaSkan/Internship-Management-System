package Internship.Management.System.account.profile;

import java.security.Principal;
import java.util.UUID;

/** M1 adapter resolves the principal against the current, active account. */
public interface CurrentAccount {
    Actor requireActive(Principal principal);

    record Actor(UUID userId, Role role, Long organizationId) {
    }

    enum Role {
        STUDENT, COMPANY_RECRUITER, COMPANY_ADMIN, UNIVERSITY_ADMIN
    }
}
