package Internship.Management.System.organization;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import Internship.Management.System.account.CompanyAdmin;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Company> findByAdministrator(CompanyAdmin administrator);
}