package Internship.Management.System.organization.succession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
import java.util.Optional;
public interface SuccessionRequestRepository extends JpaRepository<SuccessionRequest,UUID> {
    boolean existsByCandidateUserIdAndUniversityIdAndStatus(UUID candidateId, Long universityId, SuccessionStatus status);
    Optional<SuccessionRequest> findByCandidateUserIdAndUniversityIdAndStatus(UUID candidateId, Long universityId, SuccessionStatus status);
    void deleteAllByUniversityId(Long universityId);
}
