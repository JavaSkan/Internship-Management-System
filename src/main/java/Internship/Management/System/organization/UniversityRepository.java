package Internship.Management.System.organization;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import Internship.Management.System.account.UniversityAdmin;

public interface UniversityRepository extends JpaRepository<University, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<University> findByAdministrator(UniversityAdmin administrator);
}