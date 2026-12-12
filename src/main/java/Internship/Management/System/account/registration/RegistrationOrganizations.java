package Internship.Management.System.account.registration;
import Internship.Management.System.account.UserType;
import java.util.List;
/** M1 consumer contract; M3 must provide the real directory adapter. */
public interface RegistrationOrganizations {
    record Option(Long id, String name) { }
    List<Option> listUniversities();
    List<Option> listCompanies();
    boolean exists(UserType type, Long organizationId);
}
