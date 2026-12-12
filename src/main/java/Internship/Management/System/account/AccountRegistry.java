package Internship.Management.System.account;
import Internship.Management.System.account.registration.*;
import jakarta.persistence.EntityManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
@Repository
public class AccountRegistry {
    private final UserRepository users;
    private final PendingRegistrationRepository pending;
    private final PasswordEncoder encoder;
    private final EntityManager entities;
    public AccountRegistry(UserRepository users, PendingRegistrationRepository pending, PasswordEncoder encoder, EntityManager entities) {
        this.users=users; this.pending=pending; this.encoder=encoder; this.entities=entities;
    }
    public Boolean emailExists(String email) { return users.existsByEmailIgnoreCase(email); }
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
