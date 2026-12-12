package Internship.Management.System.account;

import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.succession.SuccessionStatus;

/** Read-only context for the future login control; membership does not imply admin authority. */
public record AccountContext(UserType userType, AccountStatus accountStatus, boolean emailVerified,
                             Organization organization, SuccessionStatus successionStatus) {
}
