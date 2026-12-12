package Internship.Management.System.account.registration;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Persistence for pending form data; registered-account uniqueness is checked separately. */
public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, String> {

    Optional<PendingRegistration> findByEmail(String email);

    boolean existsByEmail(String email);
}
