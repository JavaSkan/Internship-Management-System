package Internship.Management.System.account;

import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@ConditionalOnProperty(name = "ims.accounts.erasure-enabled", havingValue = "true")
@EnableScheduling
class AccountErasureWorker {
    private static final Logger LOG = LoggerFactory.getLogger(AccountErasureWorker.class);
    private final AccountControl accounts;

    AccountErasureWorker(AccountControl accounts) {
        this.accounts = accounts;
    }

    @Scheduled(initialDelayString = "${ims.accounts.erasure-delay:60000}", fixedDelayString = "${ims.accounts.erasure-delay:60000}")
    void retryPendingErasures() {
        for (UUID id : accounts.pendingErasures()) {
            try {
                accounts.retryErasure(id);
            } catch (IOException | RuntimeException failure) {
                LOG.warn("Account erasure remains pending after {}.", failure.getClass().getSimpleName());
            }
        }
    }
}
