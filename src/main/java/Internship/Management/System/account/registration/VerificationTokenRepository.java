package Internship.Management.System.account.registration;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;

/** Lookups receive the digest computed from the submitted link, never its raw token. */
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, String> {

    @EntityGraph(attributePaths = "pendingRegistration")
    Optional<VerificationToken> findByTokenDigest(String tokenDigest);
}
