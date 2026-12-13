package Internship.Management.System.account;

import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.OrganizationControl;
import Internship.Management.System.organization.succession.AdministrationTransferControl;
import Internship.Management.System.account.access.LoginControl;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    public void completeOrganizationCreation(Organization organization) {
        if (organization.getAdministrator() != this || !getEmailVerified()) {
            throw new IllegalStateException("Only the verified incumbent can activate this organization.");
        }
        Long id = switch (organization) {
            case Company company -> company.getCompanyId();
            case University university -> university.getUniversityId();
            default -> throw new IllegalArgumentException("Unsupported organization type.");
        };
        recordEstablishedOrganization(id);
        setAccountStatus(AccountStatus.ACTIVE);
    }
    public void editOrganizationPage(OrganizationPageData changes) {
        var request = AccountRequest.forUser(this);
        request.service(OrganizationControl.class).editOrganizationPage(this, changes.organizationData(),
                request.service(LoginControl.class).accessFor(request.principal()));
    }
    public void deleteOrganization() {
        var request = AccountRequest.forUser(this);
        if (!request.service(OrganizationControl.class).deleteOrganization(this,
                request.service(LoginControl.class).accessFor(request.principal()))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Organization erasure is pending");
        }
    }
    public void transferAdministration(User successor) {
        var request = AccountRequest.forUser(this);
        var action = this instanceof UniversityAdmin ? AdministrationTransferControl.Action.ACCEPT
                : AdministrationTransferControl.Action.CONFIRM;
        request.service(AdministrationTransferControl.class).submitAction(request.principal(), successor.getUserId(), action);
    }

    protected <T> T readOwnOrganization(Function<Organization, T> read) {
        var request = AccountRequest.forUser(this);
        var transaction = new TransactionTemplate(request.service(PlatformTransactionManager.class));
        transaction.setReadOnly(true);
        return transaction.execute(status -> read.apply(request.service(OrganizationControl.class).loadOwnPage(this,
                request.service(LoginControl.class).accessFor(request.principal()))));
    }
}
