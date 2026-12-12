package Internship.Management.System.organization;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.account.registration.RegistrationOrganizations;
/** Declaration approved for M3. Return the established current administrator of the specified organization, or null if unavailable. */
public interface IOrganizationManagement extends RegistrationOrganizations {
    CompanyAdmin getCompanyAdministrator(Long companyId);
    UniversityAdmin getUniversityAdministrator(Long universityId);
}
