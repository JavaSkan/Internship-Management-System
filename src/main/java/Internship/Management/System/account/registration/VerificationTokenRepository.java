package Internship.Management.System.account.registration;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;

/** Lookups receive the digest computed from the submitted link, never its raw token. */
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, String> {

    @EntityGraph(attributePaths = "pendingRegistration")
    Optional<VerificationToken> findByTokenDigest(String tokenDigest);

    /** Scalar probe avoids caching stale token state before the registration lock. */
    @Query("select t.pendingRegistration.email from VerificationToken t where t.tokenDigest = :digest")
    Optional<String> findRegistrationEmailByTokenDigest(@Param("digest") String digest);

    /** Write-transaction lookup; serializes consumption of this link. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from VerificationToken t join fetch t.pendingRegistration where t.tokenDigest = :digest")
    Optional<VerificationToken> findForVerification(@Param("digest") String digest);
}
