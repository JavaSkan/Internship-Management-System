package Internship.Management.System.account;
import Internship.Management.System.account.registration.*;
import jakarta.persistence.EntityManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
@Repository
public class AccountRegistry {
    private final UserRepository users;
    private final PendingRegistrationRepository pending;
    private final PasswordEncoder encoder;
    private final EntityManager entities;
    private final VerificationTokenRepository tokens;
    public AccountRegistry(UserRepository users, PendingRegistrationRepository pending, PasswordEncoder encoder, EntityManager entities,
                           VerificationTokenRepository tokens) {
        this.users=users; this.pending=pending; this.encoder=encoder; this.entities=entities;
        this.tokens=tokens;
    }
    public boolean emailExists(String email) {
        return email != null && !email.isBlank() && users.existsByEmailIgnoreCase(email.strip());
    }
    /**
     * SD02 lookup accepts the opaque URL value, not an email or digest. A missing
     * token/registration is distinct from an expired or consumed token. The latter
     * are returned unchanged for checkValidity() and the later control's branches.
     * SD01 generates exactly 32 random bytes as 43 unpadded URL-safe characters.
     */
    @Transactional(readOnly = true)
    public Optional<TokenAndRegistration> findTokenAndRegistration(String rawToken) {
        if (rawToken == null || !rawToken.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        return tokens.findByTokenDigest(RegistrationControl.digest(rawToken))
                .filter(token -> token.getPendingRegistration() != null)
                .map(token -> new TokenAndRegistration(token, token.getPendingRegistration()));
    }
    public boolean pendingEmailExists(String email) { return pending.existsByEmail(email); }
    @Transactional(propagation=Propagation.MANDATORY)
    public PendingRegistration storePendingRegistration(RegistrationData data, UserType concreteType) {
        if (data.userType()!=concreteType) throw new IllegalArgumentException("Concrete type does not match registration");
        PendingRegistration registration = new PendingRegistration(data, encoder.encode(data.password()));
        // INSERT, never merge an attacker-supplied pending email over an existing registration.
        entities.persist(registration);
        return registration;
    }
}
