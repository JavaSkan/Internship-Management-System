package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToMany;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * SD01 form data retained until successful email verification creates an account.
 * Email is the persistence key (an implementation choice, not a UML-specified ID).
 * Role fields and organization context are flattened into columns so the input
 * record's plaintext password is never persisted. RegistrationControl supplies
 * the password hash and performs form, role and organization validation.
 */
@Entity
@Table(name = "pending_registrations")
public class PendingRegistration {

    @Id
    @Column(nullable = false, updatable = false)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserType concreteType;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(name = "phone_number")
    private String phoneNumber;
    @Column(name = "student_number")
    private String studentNumber;
    @Column(name = "academic_year")
    private String academicYear;
    @Column(name = "specialization")
    private String specialization;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RegistrationContext.OrganizationMode organizationMode;

    @Column(name = "organization_id")
    private Long organizationId;

    @OneToMany(mappedBy = "pendingRegistration", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<VerificationToken> verificationTokens = new ArrayList<>();

    protected PendingRegistration() {
        // Required by JPA.
    }

    public PendingRegistration(RegistrationData data, String passwordHash) {
        Objects.requireNonNull(data, "Registration data is required");
        this.email = Objects.requireNonNull(data.email(), "Email is required");
        this.passwordHash = Objects.requireNonNull(passwordHash, "Password hash is required");
        if (passwordHash.isBlank()) {
            throw new IllegalArgumentException("Password hash must not be blank");
        }
        this.concreteType = Objects.requireNonNull(data.userType(), "Concrete type is required");
        this.firstName = Objects.requireNonNull(data.firstName(), "First name is required");
        this.lastName = Objects.requireNonNull(data.lastName(), "Last name is required");
        this.phoneNumber = data.phoneNumber();
        this.studentNumber = data.studentNumber();
        this.academicYear = data.academicYear();
        this.specialization = data.specialization();
        RegistrationContext context = Objects.requireNonNull(
                data.registrationContext(), "Organization context is required");
        this.organizationMode = context.mode();
        this.organizationId = context.organizationId();
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserType getConcreteType() {
        return concreteType;
    }

    /** Reconstructs the UML roleFields payload without the submitted password. */
    @Transient
    public RegistrationData getRoleFields() {
        return new RegistrationData(concreteType, firstName, lastName, email, null,
                phoneNumber, studentNumber, academicYear, specialization, getOrganizationContext());
    }

    @Transient
    public RegistrationContext getOrganizationContext() {
        return new RegistrationContext(organizationMode, organizationId);
    }

    public List<VerificationToken> getVerificationTokens() {
        return List.copyOf(verificationTokens);
    }

    void addVerificationToken(VerificationToken token) {
        verificationTokens.add(Objects.requireNonNull(token, "Verification token is required"));
    }

    /**
     * Invalidates all currently attached links. Resend must call this before
     * constructing the replacement, in a transaction on a managed registration.
     */
    public void invalidatePreviousTokens() {
        verificationTokens.forEach(VerificationToken::invalidate);
    }
}
