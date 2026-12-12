package Internship.Management.System.organization;

import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Optional;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.UniversityAdmin;


@Component
public class OrganizationDirectory {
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

    public List<Company> listCompanies() {
        return companyRepository.findAll();
    }

    public List<University> listUniversities() {
        return universityRepository.findAll();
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
            case Company company -> companyRepository.delete(company);
            case University university -> universityRepository.delete(university);
            default -> throw new IllegalArgumentException(
                    "Unsupported organization type.");
        }
    }
}