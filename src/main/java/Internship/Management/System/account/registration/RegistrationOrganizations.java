package Internship.Management.System.account.registration;
import Internship.Management.System.account.UserType;
import java.util.List;
/** M1 consumer contract; M3 must provide the real directory adapter. */
public interface RegistrationOrganizations {
    record Option(Long id, String name) { }
    List<Option> listUniversities();
    List<Option> listCompanies();
    boolean exists(UserType type, Long organizationId);
    /** Typed resolution supplied by M3; never fabricate organization instances. */
    default Internship.Management.System.organization.Company findCompany(Long id) {
        throw new UnsupportedOperationException("M3 company resolution is unavailable");
    }
    default Internship.Management.System.organization.University findUniversity(Long id) {
        throw new UnsupportedOperationException("M3 university resolution is unavailable");
    }
}
