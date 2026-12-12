package Internship.Management.System.account;
import Internship.Management.System.account.registration.*;
import jakarta.persistence.EntityManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import Internship.Management.System.organization.IOrganizationManagement;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.succession.SuccessionRequest;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.Duration;


@Repository
public class AccountRegistry {
    private final UserRepository users;
    private final PendingRegistrationRepository pending;
    private final PasswordEncoder encoder;
    private final EntityManager entities;
    private final VerificationTokenRepository tokens;
    private final RegistrationOrganizations organizations;
    private VerificationLinkIssuer linkIssuer;
    @Autowired
    public void setVerificationLinkIssuer(VerificationLinkIssuer issuer) {
        linkIssuer = Objects.requireNonNull(issuer);
    }
    public AccountRegistry(UserRepository users, PendingRegistrationRepository pending, PasswordEncoder encoder, EntityManager entities,
                           VerificationTokenRepository tokens, RegistrationOrganizations organizations) {
        this.users=users; this.pending=pending; this.encoder=encoder; this.entities=entities;
        this.tokens=tokens;
        this.organizations=organizations;
    }
    public boolean emailExists(String email) {
        return email != null && !email.isBlank() && users.existsByEmailIgnoreCase(email.strip());
    }
    @Transactional(readOnly = true)
    public Optional<User> findByEmail(String email) {
        if(email==null || email.isBlank()) return Optional.empty();
        return users.findByEmailIgnoreCase(email.strip().toLowerCase(Locale.ROOT));
    }
    @Transactional(readOnly = true)
    public Optional<User> findById(UUID userId) {
        return users.findById(userId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<User> findByIdForDecision(UUID userId) {
        if (users.lockAccountForDecision(userId).isEmpty()) return Optional.empty();
        User user = entities.find(User.class, userId);
        // Refresh even if the user was previously loaded in this persistence context.
        entities.refresh(user);
        return Optional.of(user);
    }

    @Transactional(readOnly = true)
    public Optional<AccountStatus> findAccountStatus(UUID userId) {
        return users.findAccountStatus(userId);
    }

    @Transactional(readOnly = true)
    public List<User> findPendingMembers(Organization organization) {
        UserType memberType;
        Class<? extends User> memberClass;
        if (organization instanceof University) {
            memberType = UserType.STUDENT;
            memberClass = Student.class;
        } else if (organization instanceof Company) {
            memberType = UserType.COMPANY_RECRUITER;
            memberClass = CompanyRecruiter.class;
        } else {
            throw new IllegalArgumentException("A university or company is required");
        }

        return users.findPendingInstitutionalMembers(getOrganizationId(organization), memberType, memberClass);
    }

    public Long getOrganizationId(Organization organization) {
        Object identifier;
        try {
            identifier = entities.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(organization);
        } catch (IllegalArgumentException unmapped) {
            throw new UnsupportedOperationException("M3 organization entity mapping is unavailable", unmapped);
        }
        if (!(identifier instanceof Long organizationId) || organizationId <= 0) {
            throw new IllegalArgumentException("A persisted organization with a positive Long ID is required");
        }
        return organizationId;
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
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<TokenAndRegistration> findTokenAndRegistrationForUpdate(String rawToken) {
        if (rawToken == null || !rawToken.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        String digest = RegistrationControl.digest(rawToken);
        var email = tokens.findRegistrationEmailByTokenDigest(digest);
        if (email.isEmpty() || pending.findForUpdate(email.get()).isEmpty()) return Optional.empty();
        return tokens.findForVerification(RegistrationControl.digest(rawToken))
                .filter(token -> token.getPendingRegistration() != null) //if the token has an active pending registration, return it in an optional
                .map(token -> new TokenAndRegistration(token, token.getPendingRegistration())); //if the operation above succeeds, combine the token and its pending Registration
    }
    public boolean pendingEmailExists(String email) { return pending.existsByEmail(email); }
    @Transactional(readOnly = true)
    public Optional<PendingRegistration> findPendingRegistration(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        return pending.findByEmail(email.strip().toLowerCase(Locale.ROOT));
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PendingRegistration> findPendingRegistrationForUpdate(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        return pending.findForUpdate(email.strip().toLowerCase(Locale.ROOT));
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidatePreviousTokens(PendingRegistration registration) {
        Objects.requireNonNull(registration).invalidatePreviousTokens();
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public String issueReplacementLink(PendingRegistration registration, Duration validityPeriod) {
        if (!Duration.ofHours(VerificationToken.VERIFICATION_DURATION).equals(validityPeriod))
            throw new IllegalArgumentException("Verification links must be valid for 24 hours");
        if (linkIssuer == null) throw new UnsupportedOperationException("VerificationLinkIssuer is unavailable");
        VerificationToken token = linkIssuer.issue(Objects.requireNonNull(registration));
        tokens.saveAndFlush(token);
        return token.getVerificationLink();
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public RecordedRequest<InstitutionalReviewRequest> recordInstitutionalReviewRequest(User account) {
        Objects.requireNonNull(account, "Account is required");
        if (!(account instanceof Student || account instanceof CompanyRecruiter))
            throw new IllegalArgumentException("Only students and recruiters require institutional review");
        var context = Objects.requireNonNull(account.getRegistrationContext());
        var management = organizationManagement();
        User reviewer = account instanceof Student
                ? management.getUniversityAdministrator(context.organizationId())
                : management.getCompanyAdministrator(context.organizationId());
        requireCurrentReviewer(reviewer);
        var request = new InstitutionalReviewRequest(account, reviewer);
        entities.persist(request);
        entities.flush();
        return new RecordedRequest<>(request, reviewer);
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public RecordedRequest<SuccessionRequest> recordSuccessionRequest(UniversityAdmin candidate) {
        Objects.requireNonNull(candidate, "Candidate is required");
        var context = Objects.requireNonNull(candidate.getRegistrationContext());
        var management = organizationManagement();
        var university = Objects.requireNonNull(management.findUniversity(context.organizationId()), "University no longer exists");
        var reviewer = management.getUniversityAdministrator(context.organizationId());
        requireCurrentReviewer(reviewer);
        var request = new SuccessionRequest(candidate, university);
        entities.persist(request);
        entities.flush();
        return new RecordedRequest<>(request, reviewer);
    }
    private IOrganizationManagement organizationManagement() {
        if (!(organizations instanceof IOrganizationManagement management))
            throw new UnsupportedOperationException("M3 IOrganizationManagement adapter is unavailable");
        return management;
    }
    private void requireCurrentReviewer(User reviewer) {
        if (reviewer == null || !reviewer.isActive()
                || (reviewer instanceof CompanyAdmin cadmin && cadmin.getCompany() == null)
                || (reviewer instanceof UniversityAdmin uadmin && uadmin.getUniversity() == null)
                || !(reviewer instanceof Administrator))
            throw new UnsupportedOperationException("Established active organization administrator is unavailable");
    }
    /**
     * Called only after successful token validation by the future SD02 control.
     * Uses pending data (already hashed), never the plaintext registration DTO.
     * The caller's transaction must also consume the token and record requests.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public User createAccount(PendingRegistration data, UserType concreteType) {
        Objects.requireNonNull(data, "Pending registration is required");
        Objects.requireNonNull(concreteType, "Concrete type is required");
        if (data.getConcreteType() != concreteType) throw new IllegalArgumentException("Concrete type does not match pending registration");
        String email = data.getEmail().strip().toLowerCase();
        if (emailExists(email)) throw new DuplicateKeyException("Email is already registered"); //no dup accounts with same email
        RegistrationData fields = data.getRoleFields();
        RegistrationContext context = data.getOrganizationContext();
        boolean existing = context.mode() == RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION;
        //
        if ((concreteType == UserType.COMPANY_ADMIN && existing)
                || ((concreteType == UserType.STUDENT || concreteType == UserType.COMPANY_RECRUITER) && !existing)
                || (existing && context.organizationId() <= 0))
            throw new IllegalArgumentException("Invalid registration context for concrete type");
        ProfileData profile = new ProfileData(fields.firstName(), fields.lastName(), email, fields.phoneNumber());
        User account = switch (concreteType) {
            case STUDENT -> new Student(profile, data.getPasswordHash(), true,
                    new AcademicInformation(fields.studentNumber(), fields.academicYear(), fields.specialization()),
                    Objects.requireNonNull(organizations.findUniversity(context.organizationId()), "Selected university no longer exists"));
            case COMPANY_RECRUITER -> new CompanyRecruiter(profile, data.getPasswordHash(), true,
                    Objects.requireNonNull(organizations.findCompany(context.organizationId()), "Selected company no longer exists"));
            case COMPANY_ADMIN -> new CompanyAdmin(profile, data.getPasswordHash(), true);
            case UNIVERSITY_ADMIN -> {
                UniversityAdmin admin = new UniversityAdmin(profile, data.getPasswordHash(), true);
                if (existing) {
                    Objects.requireNonNull(organizations.findUniversity(context.organizationId()), "Selected university no longer exists");
                    admin.initializeSuccessionCandidate();
                }
                yield admin;
            }
        };
        account.initializeRegistrationContext(context);
        // INSERT instead of merge: never overwrite an existing account with an assigned UUID.
        // Flushing exposes uniqueness/mapping failures before reporting creation success.
        entities.persist(account);
        entities.flush();
        return account;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public PendingRegistration storePendingRegistration(RegistrationData data, UserType concreteType) {
        if (data.userType()!=concreteType) throw new IllegalArgumentException("Concrete type does not match registration");
        PendingRegistration registration = new PendingRegistration(data, encoder.encode(data.password()));
        // INSERT, never merge an attacker-supplied pending email over an existing registration.
        entities.persist(registration);
        return registration;
    }
}
