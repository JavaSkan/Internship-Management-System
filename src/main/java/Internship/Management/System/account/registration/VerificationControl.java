package Internship.Management.System.account.registration;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserType;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.organization.succession.SuccessionRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.Objects;
import java.util.Locale;
import java.time.Duration;
import static Internship.Management.System.account.registration.VerificationResult.Status.*;

/** SD02 email verification, request submission and verification-link resending. */
@Service
public class VerificationControl {
    private final AccountRegistry registry;
    private final VerificationTokenRepository tokens;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private INotificationManagement notifications;
    private EmailService emailService;
    @Autowired
    public void setEmailService(EmailService emailService) {
        this.emailService = Objects.requireNonNull(emailService);
    }

    public DeliveryResult resendVerificationEmail(String email) {
        if (email == null || email.isBlank() || email.strip().length() > 255)
            return DeliveryResult.RESEND_NOT_AVAILABLE;
        if (emailService == null) throw new UnsupportedOperationException("EmailService is unavailable");
        String canonical = email.strip().toLowerCase(Locale.ROOT);
        String link = transactions.execute(status -> {
            var pending = registry.findPendingRegistrationForUpdate(canonical);
            if (pending.isEmpty() || registry.emailExists(canonical)) return null;
            registry.invalidatePreviousTokens(pending.get());
            return registry.issueReplacementLink(pending.get(), Duration.ofHours(24));
        });
        if (link == null) return DeliveryResult.RESEND_NOT_AVAILABLE;
        // Delivery failure cannot roll back or erase the committed pending request.
        try { return emailService.sendVerificationEmail(canonical, link); }
        catch (SmtpEmailService.DeliveryFailure failure) { throw failure; }
        catch (org.springframework.mail.MailException failure) { return DeliveryResult.NOT_SENT; }
    }

    @Autowired(required = false)
    public void setNotificationManagement(INotificationManagement notifications) {
        this.notifications = Objects.requireNonNull(notifications);
    }

    /** Explicit account input keeps this UML context helper stateless and thread-safe. */
    public RegistrationContext determineRegistrationContext(User account) {
        Objects.requireNonNull(account, "Account is required");
        var context = Objects.requireNonNull(account.getRegistrationContext(), "Registration context is required");
        boolean existing = context.mode() == RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION;
        if ((account.getUserType() == UserType.COMPANY_ADMIN && existing)
                || ((account.getUserType() == UserType.STUDENT || account.getUserType() == UserType.COMPANY_RECRUITER) && !existing))
            throw new IllegalArgumentException("Registration context does not match the account role");
        return context;
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public void requestInstitutionalVerification(User account) {
        var recorded = registry.recordInstitutionalReviewRequest(account);
        var request = recorded.request();
        notifyRequest(recorded.recipient(), new RequestSubmitted(request.getRequestId(), account.getUserId(),
                account.getUserType(), request.getOrganizationId()));
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public SuccessionRequest submitSuccessionRequest(UniversityAdmin candidate) {
        var recorded = registry.recordSuccessionRequest(candidate);
        var request = recorded.request();
        notifyRequest(recorded.recipient(), new RequestSubmitted(request.getRequestId(), candidate.getUserId(),
                candidate.getUserType(), request.getUniversityId()));
        return request;
    }
    private void notifyRequest(User recipient, RequestSubmitted details) {
        if (notifications == null) throw new UnsupportedOperationException("M5 INotificationManagement is unavailable");
        notifications.notifyUser(recipient, Internship.Management.System.notification.NotificationEvent.REQUEST_SUBMITTED, details);
    }

    public VerificationControl(AccountRegistry registry, VerificationTokenRepository tokens,
                               Clock clock, PlatformTransactionManager manager) {
        this.registry = registry;
        this.tokens = tokens;
        this.clock = clock;
        transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public VerificationResult verifyEmail(String rawToken) {
        try {
            // execute returns only after commit; commit/flush failures cannot report success.
            return Objects.requireNonNull(transactions.execute(status -> verifyInTransaction(rawToken)));
        } catch (UnsupportedOperationException unavailable) {
            // A runtime exception has already rolled back both account and consumption.
            return new VerificationResult(DEPENDENCY_UNAVAILABLE);
        } catch (DuplicateKeyException duplicate) {
            return new VerificationResult(ALREADY_REGISTERED);
        } catch (ConcurrencyFailureException conflict) {
            return new VerificationResult(RETRY_REQUIRED);
        }
    }

    private VerificationResult verifyInTransaction(String rawToken) {
        var lookup = registry.findTokenAndRegistrationForUpdate(rawToken);
        if (lookup.isEmpty()) return new VerificationResult(INVALID_LINK);
        var token = lookup.get().token();
        var registration = lookup.get().registration();
        TokenValidity validity = token.checkValidity(clock);
        // SD02 checks registered email after validity, before choosing expired/used branches.
        if (registry.emailExists(registration.getEmail())) return new VerificationResult(ALREADY_REGISTERED);
        if (validity == TokenValidity.EXPIRED) return new VerificationResult(EXPIRED_LINK);
        if (validity != TokenValidity.VALID) return new VerificationResult(INVALID_LINK);
        User account = registry.createAccount(registration, registration.getConcreteType());
        token.invalidate(clock);
        var context = determineRegistrationContext(account);
        if (context.mode() == RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION) {
            if (account instanceof UniversityAdmin candidate) submitSuccessionRequest(candidate);
            else requestInstitutionalVerification(account);
        }
        tokens.flush();
        return new VerificationResult(VERIFICATION_SUCCESSFUL);
    }
}
