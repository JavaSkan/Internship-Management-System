package Internship.Management.System.organization;

import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Optional;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.account.UserType;


@Component
public class OrganizationDirectory implements IOrganizationManagement {
    private final CompanyRepository companyRepository;
    private final UniversityRepository universityRepository;

    public OrganizationDirectory(
            CompanyRepository companyRepository,
            UniversityRepository universityRepository) {
        this.companyRepository = companyRepository;
        this.universityRepository = universityRepository;
    }

    public boolean organizationExists(String name) {
        return companyRepository.existsByNameIgnoreCase(name) || universityRepository.existsByNameIgnoreCase(name);
    }

    public Organization save(Organization organization) {
        return switch (organization) {
            case Company company -> companyRepository.save(company);
            case University university -> universityRepository.save(university);
            default -> throw new IllegalArgumentException("Unsupported organization type.");
        };
    }

    public List<Option> listCompanies() {
        return companyRepository.findAll().stream().map(company -> new Option(company.getCompanyId(), company.getName())).toList();
    }

    public List<Option> listUniversities() {
        return universityRepository.findAll().stream().map(university -> new Option(university.getUniversityId(), university.getName())).toList();
    }

    @Override
    public boolean exists(UserType type, Long id) {
        return id != null && switch (type) {
            case STUDENT, UNIVERSITY_ADMIN -> universityRepository.existsById(id);
            case COMPANY_RECRUITER, COMPANY_ADMIN -> companyRepository.existsById(id);
        };
    }

    @Override public Company findCompany(Long id) { return findCompanyById(id).orElse(null); }
    @Override public University findUniversity(Long id) { return findUniversityById(id).orElse(null); }
    @Override public CompanyAdmin getCompanyAdministrator(Long id) {
        return findCompanyById(id).map(Company::getAdministrator).orElse(null);
    }
    @Override public UniversityAdmin getUniversityAdministrator(Long id) {
        return findUniversityById(id).map(University::getAdministrator).orElse(null);
    }

    public Optional<Company> findCompanyById(Long id) {
        return companyRepository.findById(id);
    }

    public Optional<University> findUniversityById(Long id) {
        return universityRepository.findById(id);
    }

    public Optional<? extends Organization> findOwnedOrganization(
            Administrator administrator) {

        if (administrator instanceof CompanyAdmin companyAdmin) {
            return companyRepository.findByAdministrator(companyAdmin);
        }

        if (administrator instanceof UniversityAdmin universityAdmin) {
            return universityRepository.findByAdministrator(universityAdmin);
        }

        return Optional.empty();
    }

    public void delete(Organization organization) {
        switch (organization) {
            case Company company -> {
                company.clearAdministratorForRemoval();
                companyRepository.delete(company);
                companyRepository.flush();
            }
            case University university -> {
                university.getAdministrator().synchronizeUniversityAssignment(null);
                universityRepository.delete(university);
                universityRepository.flush();
            }
            default -> throw new IllegalArgumentException(
                    "Unsupported organization type.");
        }
    }
}
