package Internship.Management.System.account;

import Internship.Management.System.organization.Organization;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;

/** Factory Method creator. M3 owns the products and organization persistence workflow. */
@Entity
@Table(name = "administrators")
public abstract class Administrator extends User {
    protected Administrator() { }
    protected Administrator(ProfileData profile, String passwordHash, boolean emailVerified) {
        super(profile, passwordHash, emailVerified);
    }
    public Organization createOrganizationPage(OrganizationPageData data) {
        Objects.requireNonNull(data, "Organization page data is required");
        //!Boolean.TRUE.equals(getEmailVerified())
        if (!getEmailVerified() || organizationContext() != null) {
            throw new IllegalStateException("An email-verified administrator without an organization is required");
        }
        return createOrganization(data);
    }
    protected abstract Organization createOrganization(OrganizationPageData data);
    public void editOrganizationPage(OrganizationPageData changes) { throw unavailable("M3 organization editing"); }
    public void deleteOrganization() { throw unavailable("M3 organization closure"); }
    public void transferAdministration(User successor) { throw unavailable("M1 administration transfer workflow"); }
}
