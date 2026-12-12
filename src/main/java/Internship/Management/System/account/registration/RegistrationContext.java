package Internship.Management.System.account.registration;

import java.util.Objects;

/**
 * Organization selection made during SD01, before any account or page is created.
 * The mode/ID representation is an implementation choice; organization existence
 * and compatibility with the selected user type are checked by RegistrationControl.
 * An existing ID identifies a company for a recruiter, or a university for a
 * student or university administrator succession candidate.
 */
public record RegistrationContext(OrganizationMode mode, Long organizationId) {

    public RegistrationContext {
        Objects.requireNonNull(mode, "Organization mode is required");
        if (mode == OrganizationMode.EXISTING_ORGANIZATION && organizationId == null) {
            throw new IllegalArgumentException("An existing organization requires an ID");
        }
        if (mode == OrganizationMode.NEW_ORGANIZATION && organizationId != null) {
            throw new IllegalArgumentException("A new organization must not have an ID yet");
        }
    }

    public static RegistrationContext newOrganization() {
        return new RegistrationContext(OrganizationMode.NEW_ORGANIZATION, null);
    }

    public static RegistrationContext existingOrganization(Long organizationId) {
        return new RegistrationContext(OrganizationMode.EXISTING_ORGANIZATION, organizationId);
    }

    public enum OrganizationMode {
        NEW_ORGANIZATION,
        EXISTING_ORGANIZATION
    }
}
