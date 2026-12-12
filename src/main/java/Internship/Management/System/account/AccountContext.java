package Internship.Management.System.account;

import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.succession.SuccessionStatus;
import Internship.Management.System.account.registration.RegistrationContext;
import java.util.Objects;
import java.util.UUID;

/**
 * Read-only SD03 facts, never an access grant. Organization is the existing domain
 * reference; registrationContext retains the intended target even when M3 cannot
 * hydrate the relationship. Neither reference nor provenance proves ownership.
 */
public record AccountContext(UserType userType, AccountStatus accountStatus, boolean emailVerified,
                             Organization organization, SuccessionStatus successionStatus,
                             RegistrationContext registrationContext, UUID userId) {
    /** Legacy snapshots without identity cannot establish administrator authority. */
    public AccountContext(UserType userType, AccountStatus accountStatus, boolean emailVerified,
                          Organization organization, SuccessionStatus successionStatus, RegistrationContext registrationContext) {
        this(userType, accountStatus, emailVerified, organization, successionStatus, registrationContext, null);
    }
    public AccountContext {
        Objects.requireNonNull(userType, "User type is required");
        Objects.requireNonNull(accountStatus, "Account status is required");
    }

    /** Diagnostic classification of organization evidence, not an AccessLevel. */
    public OrganizationState organizationState() {
        if (userType == UserType.UNIVERSITY_ADMIN
                && (successionStatus == SuccessionStatus.PENDING || successionStatus == SuccessionStatus.REJECTED))
            return OrganizationState.SUCCESSION_CANDIDATE;
        boolean administrator = userType == UserType.COMPANY_ADMIN || userType == UserType.UNIVERSITY_ADMIN;
        if (organization != null) return administrator
                ? OrganizationState.ADMINISTRATOR_REFERENCE_UNVERIFIED
                : OrganizationState.MEMBERSHIP_REFERENCE_UNVERIFIED;
        if (registrationContext == null) return OrganizationState.UNKNOWN;
        if (administrator && registrationContext.mode() == RegistrationContext.OrganizationMode.NEW_ORGANIZATION
                && successionStatus == null) return OrganizationState.NEW_ORGANIZATION_REGISTRATION;
        if (userType == UserType.UNIVERSITY_ADMIN) return OrganizationState.SUCCESSION_CANDIDATE;
        if (!administrator) return OrganizationState.MEMBERSHIP_REFERENCE_UNVERIFIED;
        return OrganizationState.UNKNOWN;
    }

    public enum OrganizationState {
        UNKNOWN,
        NEW_ORGANIZATION_REGISTRATION,
        MEMBERSHIP_REFERENCE_UNVERIFIED,
        ADMINISTRATOR_REFERENCE_UNVERIFIED,
        SUCCESSION_CANDIDATE
    }
}
