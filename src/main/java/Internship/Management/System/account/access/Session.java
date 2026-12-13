package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.UserType;
import java.util.UUID;

/** Browser session view. The authentication session identifier stays in its cookie. */
public record Session(UUID userId, String displayName, UserType userType, AccountStatus accountStatus,
                      boolean emailVerified, AccessLevel accessLevel, Long organizationId, String organizationName) { }
