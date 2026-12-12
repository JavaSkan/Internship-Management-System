package Internship.Management.System.account.access;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import Internship.Management.System.account.*;
import Internship.Management.System.organization.*;
import Internship.Management.System.organization.succession.SuccessionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.util.List;
import java.util.UUID;
import Internship.Management.System.account.registration.RegistrationContext;
import static Internship.Management.System.account.access.CredentialValidationResult.Status.*;

/** SD03 credentials, access policy and Spring Security session establishment. */
@Service
public class LoginControl {
    private final AuthenticationManager authenticationManager;
    private IOrganizationManagement organizations;
    private SessionAuthenticationStrategy sessionStrategy;
    private HttpSessionSecurityContextRepository sessionContexts;

    @Autowired
    void configureSessions(SessionAuthenticationStrategy strategy, HttpSessionSecurityContextRepository contexts) {
        sessionStrategy = strategy;
        sessionContexts = contexts;
    }

    @Transactional(readOnly = true)
    public Session login(String email, String password) {
        var account = validateCredentials(email, password);
        if (account.status() == INVALID_INPUT) {
            throw new InvalidLoginInputException();
        }
        if (account.status() != VALID_CREDENTIALS
                || !account.accountContext().emailVerified()
                || !account.userId().equals(account.accountContext().userId())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return createSession(account, determineAccessLevel(account.accountContext()));
    }

    static final class InvalidLoginInputException extends AuthenticationException {
        InvalidLoginInputException() {
            super("Enter a valid email address and password.");
        }
    }

    // Only login may turn verified credentials and a server-selected access level into a session.
    private Session createSession(CredentialValidationResult account, AccessLevel access) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request)
                || request.getResponse() == null || request.getResponse().isCommitted()) {
            throw new IllegalStateException("Login requires an active HTTP request and response");
        }
        var session = new Session(UUID.randomUUID(), account.userId(), access, account.accountContext().accountStatus());
        var authorities = new java.util.ArrayList<>(List.of(
                new SimpleGrantedAuthority("ROLE_" + account.accountContext().userType().name()),
                new SimpleGrantedAuthority(access.name())));
        if (canDiscoverOffers(account.accountContext(), access)) {
            authorities.add(new SimpleGrantedAuthority(SecurityConfig.STUDENT_DISCOVERY));
        }
        var authentication = UsernamePasswordAuthenticationToken.authenticated(session, null, authorities);
        sessionStrategy.onAuthentication(authentication, request.getRequest(), request.getResponse());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        sessionContexts.saveContext(context, request.getRequest(), request.getResponse());
        SecurityContextHolder.setContext(context);
        return session;
    }

    private boolean canDiscoverOffers(AccountContext context, AccessLevel access) {
        if (context.userType() != UserType.STUDENT) return false;
        if (access == AccessLevel.FULL_ROLE_ACCESS) return true;
        var registration = context.registrationContext();
        return access == AccessLevel.RESTRICTED && context.emailVerified()
                && context.accountStatus() == AccountStatus.PENDING && context.successionStatus() == null
                && (context.organization() == null || context.organization() instanceof University)
                && registration != null && registration.mode() == RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION
                && registration.organizationId() > 0;
    }
    @Autowired(required=false)
    public void setOrganizationManagement(IOrganizationManagement organizations) {
        this.organizations=Objects.requireNonNull(organizations);
    }
    /** SD03 policy only. This method neither authenticates nor creates a session. */
    @Transactional(readOnly=true)
    public AccessLevel determineAccessLevel(AccountContext context) {
        if(context==null || context.userId()==null || !context.emailVerified()
                || context.accountStatus()==AccountStatus.REJECTED) return AccessLevel.RESTRICTED;
        boolean administrator=context.userType()==UserType.COMPANY_ADMIN || context.userType()==UserType.UNIVERSITY_ADMIN;
        if(context.successionStatus()!=null && context.userType()!=UserType.UNIVERSITY_ADMIN)
            return AccessLevel.RESTRICTED;
        if(context.successionStatus()==SuccessionStatus.PENDING || context.successionStatus()==SuccessionStatus.REJECTED)
            return AccessLevel.RESTRICTED;
        RegistrationContext registration=context.registrationContext();
        if(registration==null || (registration.organizationId()!=null && registration.organizationId()<=0))
            return AccessLevel.RESTRICTED;
        // Explicitly approved SD03 exception: new admins are not awaiting institutional review.
        if(administrator && context.organization()==null && context.successionStatus()==null
                && registration.mode()==RegistrationContext.OrganizationMode.NEW_ORGANIZATION)
            return AccessLevel.ORGANIZATION_CREATION;
        if(context.accountStatus()!=AccountStatus.ACTIVE
                || registration.mode()!=RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION)
            return AccessLevel.RESTRICTED;
        boolean expectedOrganization = switch(context.userType()) {
            case STUDENT, UNIVERSITY_ADMIN -> context.organization() instanceof University;
            case COMPANY_RECRUITER, COMPANY_ADMIN -> context.organization() instanceof Company;
        };
        if(!expectedOrganization) return AccessLevel.RESTRICTED;
        if(!administrator) return AccessLevel.FULL_ROLE_ACCESS;
        return authorizedAdministrator(context) ? AccessLevel.ADMINISTRATION : AccessLevel.RESTRICTED;
    }
    private boolean authorizedAdministrator(AccountContext context) {
        if(organizations==null || context.registrationContext()==null
                || context.registrationContext().organizationId()==null) return false;
        Long target=context.registrationContext().organizationId();
        try {
            if(context.userType()==UserType.COMPANY_ADMIN) {
                Company company=organizations.findCompany(target);
                CompanyAdmin incumbent=organizations.getCompanyAdministrator(target);
                return company!=null && company.equals(context.organization()) && incumbent!=null
                        && context.userId().equals(incumbent.getUserId())
                        && incumbent.getEmailVerified() && incumbent.getAccountStatus()==AccountStatus.ACTIVE
                        && company.equals(incumbent.getCompany());
            }
            University university=organizations.findUniversity(target);
            UniversityAdmin incumbent=organizations.getUniversityAdministrator(target);
            return university!=null && university.equals(context.organization()) && incumbent!=null
                    && context.userId().equals(incumbent.getUserId())
                    && incumbent.getEmailVerified() && incumbent.getAccountStatus()==AccountStatus.ACTIVE
                    && incumbent.getSuccessionStatus()!=SuccessionStatus.PENDING
                    && incumbent.getSuccessionStatus()!=SuccessionStatus.REJECTED
                    && university.equals(incumbent.getUniversity());
        } catch(UnsupportedOperationException unavailable) { return false; }
    }
    public LoginControl(@Qualifier("credentialAuthenticationManager") AuthenticationManager authenticationManager) {
        this.authenticationManager=authenticationManager;
    }
    /** Explicit arguments keep the UML input-validation helper stateless. */
    public boolean validateInput(String email,String password) {
        return email!=null && email.strip().length()<=255
                && email.strip().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                && password!=null && !password.isBlank()
                && password.getBytes(StandardCharsets.UTF_8).length<=72;
    }
    public CredentialValidationResult validateCredentials(String email,String password) {
        if(!validateInput(email,password)) return CredentialValidationResult.failure(INVALID_INPUT);
        var attempt=UsernamePasswordAuthenticationToken.unauthenticated(email.strip().toLowerCase(Locale.ROOT),password);
        org.springframework.security.core.Authentication authenticated=null;
        try {
            authenticated=authenticationManager.authenticate(attempt);
            if(authenticated==null || !authenticated.isAuthenticated() || !(authenticated.getPrincipal() instanceof AccountPrincipal principal))
                throw new IllegalStateException("Credential manager returned an unsupported principal");
            return new CredentialValidationResult(VALID_CREDENTIALS,principal.getUserId(),principal.getAccountContext());
        } catch(DisabledException unverified) {
            return CredentialValidationResult.failure(EMAIL_NOT_VERIFIED);
        } catch(BadCredentialsException | org.springframework.security.core.userdetails.UsernameNotFoundException invalid) {
            return CredentialValidationResult.failure(INVALID_CREDENTIALS);
        } finally {
            attempt.eraseCredentials();
            if(authenticated instanceof CredentialsContainer container) container.eraseCredentials();
        }
    }
}
