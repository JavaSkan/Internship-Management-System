package Internship.Management.System.organization.succession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SuccessionRequestRepository extends JpaRepository<SuccessionRequest,UUID> {
    boolean existsByCandidateUserIdAndUniversityIdAndStatus(UUID candidateId, Long universityId, SuccessionStatus status);
}
