package Internship.Management.System.account.registration;

import Internship.Management.System.account.AccountRegistry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.util.Objects;
import static Internship.Management.System.account.registration.VerificationResult.Status.*;

/** SD02 core only. Request submission and resend deliberately remain unavailable. */
@Service
public class VerificationControl {
    private final AccountRegistry registry;
    private final VerificationTokenRepository tokens;
    private final Clock clock;
    private final TransactionTemplate transactions;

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
        registry.createAccount(registration, registration.getConcreteType());
        token.invalidate(clock);
        var context = registration.getOrganizationContext();
        if (context.mode() == RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION) {
            throw new UnsupportedOperationException("Institutional/succession request submission is deferred");
        }
        tokens.flush();
        return new VerificationResult(VERIFICATION_SUCCESSFUL);
    }
}
