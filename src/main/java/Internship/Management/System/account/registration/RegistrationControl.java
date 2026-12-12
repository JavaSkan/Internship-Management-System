package Internship.Management.System.account.registration;
import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.UserType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import static Internship.Management.System.account.registration.RegistrationContext.OrganizationMode.*;
import static Internship.Management.System.account.registration.RegistrationResult.Status.*;
/** SD01 only: no account creation, email consumption, institutional approval or login. */
@Service
public class RegistrationControl {
    private final AccountRegistry registry;
    private final RegistrationOrganizations organizations;
    private final EmailService email;
    private final VerificationTokenRepository tokens;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final SecureRandom random;
    private final String verificationUrl;
    public RegistrationControl(AccountRegistry registry, RegistrationOrganizations organizations, EmailService email,
            VerificationTokenRepository tokens, TransactionTemplate transactions, Clock clock, SecureRandom random,
            @Value("${ims.registration.verification-url:}") String verificationUrl) {
        this.registry=registry; this.organizations=organizations; this.email=email; this.tokens=tokens;
        this.transactions=transactions; this.clock=clock; this.random=random; this.verificationUrl=verificationUrl;
    }
    public List<RegistrationOrganizations.Option> listUniversitiesForRegistration() { return organizations.listUniversities(); }
    public List<RegistrationOrganizations.Option> listCompaniesForRegistration() { return organizations.listCompanies(); }
    public RegistrationContext.OrganizationMode selectOrganizationMode(UserType type, RegistrationContext.OrganizationMode mode) {
        if (type==null || mode==null || (type==UserType.COMPANY_ADMIN && mode!=NEW_ORGANIZATION)
                || ((type==UserType.STUDENT || type==UserType.COMPANY_RECRUITER) && mode!=EXISTING_ORGANIZATION))
            throw new IllegalArgumentException("Organization mode is not allowed for this account type");
        return mode;
    }
    public UserType resolveAccountType(RegistrationData data) {
        selectOrganizationMode(data.userType(), data.registrationContext().mode());
        return data.userType();
    }
    public RegistrationResult register(RegistrationData input) {
        List<String> errors = validateData(input);
        if (!errors.isEmpty()) return new RegistrationResult(VALIDATION_ERROR, errors);
        RegistrationData data = canonical(input);
        String link;
        try {
            link = transactions.execute(status -> {
                if (registry.emailExists(data.email()) || registry.pendingEmailExists(data.email())) return null;
                UserType type = resolveAccountType(data);
                if (data.registrationContext().mode()==EXISTING_ORGANIZATION
                        && !organizations.exists(type,data.registrationContext().organizationId()))
                    throw new IllegalArgumentException("Selected organization is unavailable");
                PendingRegistration registration = storePendingRegistration(data, type);
                VerificationToken token = generateVerificationLink(registration);
                tokens.saveAndFlush(token);
                return token.getVerificationLink();
            });
        } catch (DataIntegrityViolationException collision) {
            return new RegistrationResult(VALIDATION_ERROR,List.of("Registration conflicts with existing data"));
        } catch (IllegalArgumentException invalid) {
            return new RegistrationResult(VALIDATION_ERROR,List.of("Invalid registration or organization selection"));
        }
        if (link==null) return new RegistrationResult(VALIDATION_ERROR,List.of("Email is already registered or awaiting verification"));
        // Transaction has committed before SMTP: a mail failure retains the pending request.
        DeliveryResult delivery = email.sendVerificationEmail(data.email(),link);
        return new RegistrationResult(delivery==DeliveryResult.SENT ? VERIFICATION_EMAIL_SENT : EMAIL_NOT_SENT,List.of());
    }
    public PendingRegistration storePendingRegistration(RegistrationData data, UserType type) {
        return registry.storePendingRegistration(data,type);
    }
    public VerificationToken generateVerificationLink(PendingRegistration registration) {
        //URI is a compact sequence of characters that identifies an abstract or physical resource (location)
        URI endpoint = URI.create(verificationUrl);
        if (!endpoint.isAbsolute() || !("https".equals(endpoint.getScheme()) || "http".equals(endpoint.getScheme()))
                || endpoint.getHost()==null || endpoint.getRawQuery()!=null || endpoint.getFragment()!=null || endpoint.getUserInfo()!=null)
            throw new IllegalStateException("Configure an absolute HTTP(S) ims.registration.verification-url without query or fragment");
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        VerificationToken token = new VerificationToken(digest(raw),registration,clock);
        token.setVerificationLink(UriComponentsBuilder.fromUri(endpoint).queryParam("token",raw).build().toUriString());
        return token;
    }
    /** SHA-256 of the opaque bearer value; SD02 must use the same digest algorithm. */
    public static String digest(String raw) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    /** performs test on every registration field. */
    private List<String> validateData(RegistrationData data) {
        if (data==null) return List.of("Registration data is required");
        List<String> errors = new ArrayList<>();
        if (data.email()==null || data.email().length()>255 || !data.email().strip().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) errors.add("A valid email is required");
        if (data.password()==null || data.password().isBlank() || data.password().getBytes(StandardCharsets.UTF_8).length>72) errors.add("A nonblank password of at most 72 UTF-8 bytes is required");
        if (data.firstName()==null || data.firstName().isBlank() || data.firstName().length()>255) errors.add("First name is required (maximum 255 characters)");
        if (data.lastName()==null || data.lastName().isBlank() || data.lastName().length()>255) errors.add("Last name is required (maximum 255 characters)");
        for (String value : Arrays.asList(data.phoneNumber(),data.studentNumber(),data.academicYear(),data.specialization()))
            if (value!=null && value.length()>255) errors.add("Profile fields must not exceed 255 characters");
        if (data.userType()==null || data.registrationContext()==null) errors.add("Account type and organization context are required");
        else {
            try { selectOrganizationMode(data.userType(),data.registrationContext().mode()); }
            catch (IllegalArgumentException invalid) { errors.add("Organization mode is not allowed for this account type"); }
            Long id = data.registrationContext().organizationId();
            if (id!=null && id<=0) errors.add("Organization ID must be positive");
        }
        if (data.userType()==UserType.STUDENT && (blank(data.studentNumber()) || blank(data.academicYear()) || blank(data.specialization()))) errors.add("Student academic fields are required");
        return errors;
    }
    private boolean blank(String value) { return value==null || value.isBlank(); }
    private RegistrationData canonical(RegistrationData d) {
        return new RegistrationData(d.userType(),d.firstName().strip(),d.lastName().strip(),d.email().strip().toLowerCase(Locale.ROOT),
                d.password(),d.phoneNumber(),d.userType()==UserType.STUDENT?d.studentNumber():null,
                d.userType()==UserType.STUDENT?d.academicYear():null,d.userType()==UserType.STUDENT?d.specialization():null,d.registrationContext());
    }
}
