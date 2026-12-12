package Internship.Management.System.account.registration;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
@Configuration
public class RegistrationConfiguration {
    @Bean @ConditionalOnMissingBean PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }
    @Bean @ConditionalOnMissingBean Clock registrationClock() { return Clock.systemUTC(); }
    @Bean @ConditionalOnMissingBean SecureRandom registrationRandom() { return new SecureRandom(); }
    @Bean @ConditionalOnMissingBean TransactionTemplate registrationTransactions(PlatformTransactionManager manager) {
        TransactionTemplate template = new TransactionTemplate(manager);
        template.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }
    @Bean @ConditionalOnMissingBean(RegistrationOrganizations.class)
    RegistrationOrganizations unavailableOrganizations() {
        return new RegistrationOrganizations() {
            private UnsupportedOperationException unavailable() { return new UnsupportedOperationException("M3 registration organization directory adapter is unavailable"); }
            public List<Option> listUniversities() { throw unavailable(); }
            public List<Option> listCompanies() { throw unavailable(); }
            public boolean exists(Internship.Management.System.account.UserType type, Long id) { throw unavailable(); }
        };
    }
}
