package Internship.Management.System.account;

import Internship.Management.System.notification.Notification;
import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.succession.SuccessionStatus;
import jakarta.persistence.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import Internship.Management.System.account.registration.RegistrationContext;

/** Account identity. Email verification and institutional approval are separate facts. */
@Entity
@Table(name = "ims_users")
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class User {
    private static final PasswordEncoder PASSWORD_ENCODER = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Id
    @Column(name = "user_id")
    private UUID userId;
    @Column(nullable = false)
    private String firstName;
    @Column(nullable = false)
    private String lastName;
    @Column(nullable = false, unique = true)
    private String email;
    @Column(nullable = false)
    private String passwordHash;
    @Column(name = "phone_number")
    private String phoneNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus accountStatus;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private boolean emailVerified;

    // M1 registration provenance, not a replacement for M3 organization relationships.
    @Enumerated(EnumType.STRING)
    @Column(name = "registration_mode")
    private RegistrationContext.OrganizationMode registrationMode;
    @Column(name = "registration_organization_id")
    private Long registrationOrganizationId;

    //Transient means that JPA will not take it into consideration to sync it with the Database.
    @Transient
    public RegistrationContext getRegistrationContext() {
        return registrationMode == null ? null : new RegistrationContext(registrationMode, registrationOrganizationId);
    }

    void initializeRegistrationContext(RegistrationContext context) {
        Objects.requireNonNull(context, "Registration context is required");
        if (registrationMode != null) throw new IllegalStateException("Registration context is already initialized");
        registrationMode = context.mode();
        registrationOrganizationId = context.organizationId();
    }

    protected void recordEstablishedOrganization(long organizationId) {
        registrationMode = RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION;
        registrationOrganizationId = organizationId;
    }

    protected User() {
        // protected constructors are needed by JPA.
    }

    /** Trusted backend input: encodedPassword is a hash from pending registration, not raw input. */
    protected User(ProfileData profile, String encodedPassword, boolean emailVerified) {
        Objects.requireNonNull(profile, "Profile is required");
        firstName = requireText(profile.firstName(), "First name");
        lastName = requireText(profile.lastName(), "Last name");
        email = requireText(profile.email(), "Email");
        passwordHash = requireText(encodedPassword, "Password hash");
        if (!encodedPassword.matches("\\{bcrypt}\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}")) {
            throw new IllegalArgumentException("A delegating BCrypt PasswordEncoder hash is required");
        }
        phoneNumber = profile.phoneNumber();
        userId = UUID.randomUUID();
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
        accountStatus = AccountStatus.PENDING;
        this.emailVerified = emailVerified;
    }

    protected static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }

    public UUID getUserId() { return userId; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getPhoneNumber() { return phoneNumber; }
    public AccountStatus getAccountStatus() { return accountStatus; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean getEmailVerified() { return emailVerified; }
    public abstract UserType getUserType();

    public void updateProfile(ProfileData data) {
        Objects.requireNonNull(data, "Profile is required");
        String nextFirstName = requireText(data.firstName(), "First name");
        String nextLastName = requireText(data.lastName(), "Last name");
        if (!email.equals(data.email())) throw new IllegalArgumentException("Email changes require a separate identity workflow");
        firstName = nextFirstName;
        lastName = nextLastName;
        phoneNumber = data.phoneNumber();
    }

    /** Credential operation only; SD07's control must check the current password first. */
    public void changePassword(String newPassword) {
        passwordHash = PASSWORD_ENCODER.encode(requireText(newPassword, "Password"));
    }
    public boolean verifyPassword(String password) {
        return password != null && PASSWORD_ENCODER.matches(password, passwordHash);
    }
    public boolean isActive() {
        return emailVerified && accountStatus == AccountStatus.ACTIVE;
    }
    public void setAccountStatus(AccountStatus status) {
        accountStatus = Objects.requireNonNull(status, "Account status is required");
    }
    public void markEmailVerified() { emailVerified = true; }
    void disableForErasure() {
        emailVerified = false;
        accountStatus = AccountStatus.REJECTED;
    }
    public ProfileData getPersonalData() { return new ProfileData(firstName, lastName, email, phoneNumber); }
    public AccountContext getAccountContext() {
        return new AccountContext(getUserType(), accountStatus, emailVerified, organizationContext(),
                successionContext(), getRegistrationContext(), userId);
    }
    protected Organization organizationContext() { return null; }
    protected SuccessionStatus successionContext() { return null; }
    @PrePersist
    @PreUpdate
    private void checkPersistenceDependencies() { requirePersistenceMappings(); }
    /** Fail rather than silently dropping an unmapped organization relationship. */
    protected void requirePersistenceMappings() { }
    public int deleteAccount() {
        var request = AccountRequest.forUser(this);
        return request.service(AccountControl.class).requestDeletion(request.principal(), getUserId())
                == AccountControl.DeletionStatus.DELETED ? 200 : 202;
    }
    public List<Notification> viewNotifications() {
        return AccountRequest.forUser(this)
                .service(Internship.Management.System.notification.INotificationManagement.class).getUserNotifications(this);
    }
    protected static UnsupportedOperationException unavailable(String dependency) {
        return new UnsupportedOperationException(dependency + " is not implemented");
    }
}
