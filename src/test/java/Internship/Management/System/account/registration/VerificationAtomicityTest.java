package Internship.Management.System.account.registration;
import Internship.Management.System.account.*;
import Internship.Management.System.account.access.*;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.IOrganizationManagement;
import Internship.Management.System.organization.succession.SuccessionRequest;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static Internship.Management.System.account.registration.VerificationResult.Status.*;

/** Real transactions and row locks against test-only H2. Never loads application/Neon configuration. */
class VerificationAtomicityTest {
    private SessionFactory factory;
    private TransactionTemplate transactions;
    private EntityManager entities;
    private VerificationControl control;
    private AccountRegistry registry;
    private final Clock issuerClock = Clock.fixed(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS), ZoneOffset.UTC);
    private final List<String> deliveredLinks = Collections.synchronizedList(new ArrayList<>());
    private DeliveryResult deliveryResult = DeliveryResult.SENT;
    private final String raw="A".repeat(43);
    @BeforeEach void setup() {
        var configuration=new Configuration()
                .setProperty("hibernate.connection.driver_class","org.h2.Driver")
                .setProperty("hibernate.connection.url","jdbc:h2:mem:"+UUID.randomUUID()+";LOCK_TIMEOUT=10000")
                .setProperty("hibernate.hbm2ddl.auto","create-drop");
        for (Class<?> type:List.of(User.class,Administrator.class,Student.class,CompanyRecruiter.class,
                CompanyAdmin.class,UniversityAdmin.class,PendingRegistration.class,VerificationToken.class,
                InstitutionalReviewRequest.class,SuccessionRequest.class,Internship.Management.System.organization.Company.class, Internship.Management.System.organization.University.class, Internship.Management.System.document.Document.class, Internship.Management.System.application.Application.class, Internship.Management.System.internship.Internship.class, Internship.Management.System.offer.InternshipOffer.class)) configuration.addAnnotatedClass(type);
        factory=configuration.buildSessionFactory();
        var manager=new JpaTransactionManager(factory);
        transactions=new TransactionTemplate(manager);
        entities=SharedEntityManagerCreator.createSharedEntityManager(factory);
        var repositories=new JpaRepositoryFactory(entities);
        var tokens=repositories.getRepository(VerificationTokenRepository.class);
        var organizations=mock(IOrganizationManagement.class);
        var university = new University(new Internship.Management.System.organization.OrganizationPageData("University", null, null, null, null, null, null));
        when(organizations.findUniversity(1L)).thenReturn(university);
        var incumbent = new UniversityAdmin(new ProfileData("Current", "Admin", "incumbent@example.test", null),
                PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("secret"), true, university);
        incumbent.setAccountStatus(AccountStatus.ACTIVE);
        university.assignAdministrator(incumbent);
        transactions.executeWithoutResult(status -> {
            entities.persist(incumbent);
            entities.persist(university);
        });
        when(organizations.getUniversityAdministrator(1L)).thenReturn(incumbent);
        registry=new AccountRegistry(repositories.getRepository(UserRepository.class),
                repositories.getRepository(PendingRegistrationRepository.class),
                PasswordEncoderFactories.createDelegatingPasswordEncoder(),entities,tokens,organizations);
        registry.setVerificationLinkIssuer(new VerificationLinkIssuer(issuerClock, new SecureRandom(), "https://ims.example/verify"));
        control=new VerificationControl(registry,tokens,Clock.systemUTC(),manager);
        control.setEmailService((email, link) -> {
            assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            deliveredLinks.add(link);
            return deliveryResult;
        });
    }
    @AfterEach void close() { if(factory!=null)factory.close(); }
    private void seed(boolean candidate) {
        transactions.executeWithoutResult(status->{
            var registration=new PendingRegistration(new RegistrationData(candidate?UserType.UNIVERSITY_ADMIN:UserType.COMPANY_ADMIN,
                    "Ada","Lovelace","ada@example.test",null,null,null,null,null,
                    candidate?RegistrationContext.existingOrganization(1L):RegistrationContext.newOrganization()),
                    PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("secret"));
            new VerificationToken(RegistrationControl.digest(raw),registration);
            entities.persist(registration);
        });
    }
    private long countUsers() { return transactions.execute(status->entities.createQuery("select count(u) from User u where u.email = 'ada@example.test'",Long.class).getSingleResult()); }
    private boolean consumed() { return transactions.execute(status->entities.find(VerificationToken.class,RegistrationControl.digest(raw)).getConsumedAt()!=null); }
    @Test void concurrentRequestsProduceExactlyOneAccountAndConsumeOnce() throws Exception {
        seed(false);
        var executor=Executors.newFixedThreadPool(2);
        var start=new CountDownLatch(1);
        try {
            Callable<VerificationResult.Status> task=()->{ start.await(); return control.verifyEmail(raw).status(); };
            var first=executor.submit(task); var second=executor.submit(task); start.countDown();
            var results=List.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS));
            assertEquals(1,Collections.frequency(results,VERIFICATION_SUCCESSFUL));
            assertEquals(1,Collections.frequency(results,ALREADY_REGISTERED));
            assertEquals(1,countUsers()); assertTrue(consumed());
        } finally { start.countDown(); executor.shutdownNow(); }
    }
    @Test void unavailableRequestSubmissionRollsBackAccountAndConsumption() {
        seed(true);
        assertEquals(DEPENDENCY_UNAVAILABLE,control.verifyEmail(raw).status());
        assertEquals(0,countUsers()); assertFalse(consumed());
        long requestCount = transactions.execute(status -> entities.createQuery("select count(r) from SuccessionRequest r", Long.class).getSingleResult());
        assertEquals(0L, requestCount);
        assertEquals(DEPENDENCY_UNAVAILABLE,control.verifyEmail(raw).status());
        assertEquals(0,countUsers()); assertFalse(consumed());
    }

    private List<VerificationToken> storedTokens() {
        return transactions.execute(status -> entities.createQuery("from VerificationToken", VerificationToken.class).getResultList());
    }
    private String replacementRaw() { return deliveredLinks.get(deliveredLinks.size()-1).split("token=")[1]; }
    @Test void resendReplacesEveryOldLinkWithExactly24HoursAndPreservesRegistration() {
        seed(false);
        transactions.executeWithoutResult(status -> {
            var pending = entities.find(PendingRegistration.class, "ada@example.test");
            new VerificationToken("expired-digest", pending, Clock.offset(Clock.systemUTC(), Duration.ofDays(-2)));
            var used = new VerificationToken("used-digest", pending);
            used.invalidate();
        });
        String originalHash = transactions.execute(status -> entities.find(PendingRegistration.class,"ada@example.test").getPasswordHash());
        assertEquals(DeliveryResult.SENT, control.resendVerificationEmail(" ADA@example.test "));
        var stored = storedTokens();
        assertEquals(4, stored.size());
        assertEquals(3, stored.stream().filter(token -> token.checkValidity()==TokenValidity.USED).count());
        var fresh=stored.stream().filter(token -> token.checkValidity()==TokenValidity.VALID).findFirst().orElseThrow();
        assertEquals(issuerClock.instant().plus(Duration.ofHours(24)), fresh.getExpiresAt());
        assertEquals(RegistrationControl.digest(replacementRaw()),fresh.getTokenDigest());
        assertNotEquals(raw,replacementRaw());
        assertEquals(originalHash,transactions.execute(status -> entities.find(PendingRegistration.class,"ada@example.test").getPasswordHash()));
        assertEquals(INVALID_LINK,control.verifyEmail(raw).status());
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail(replacementRaw()).status());
    }
    @Test void deliveryFailureKeepsPendingAndReplacementAndAllowsAnotherResend() {
        seed(false);
        deliveryResult=DeliveryResult.NOT_SENT;
        assertEquals(DeliveryResult.NOT_SENT,control.resendVerificationEmail("ada@example.test"));
        assertEquals(0,countUsers()); assertTrue(consumed());
        assertEquals(1,storedTokens().stream().filter(token -> token.checkValidity()==TokenValidity.VALID).count());
        deliveryResult=DeliveryResult.SENT;
        assertEquals(DeliveryResult.SENT,control.resendVerificationEmail("ada@example.test"));
        assertEquals(3,storedTokens().size());
        assertEquals(1,storedTokens().stream().filter(token -> token.checkValidity()==TokenValidity.VALID).count());
    }
    @Test void absentOrRegisteredEmailCannotReceiveReplacement() {
        assertEquals(DeliveryResult.RESEND_NOT_AVAILABLE,control.resendVerificationEmail("missing@example.test"));
        seed(false);
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail(raw).status());
        assertEquals(DeliveryResult.RESEND_NOT_AVAILABLE,control.resendVerificationEmail("ada@example.test"));
        assertEquals(1,storedTokens().size()); assertTrue(deliveredLinks.isEmpty());
    }
    @Test void issuanceFailureRollsBackInvalidationWithoutSendingMail() {
        seed(false);
        registry.setVerificationLinkIssuer(new VerificationLinkIssuer(issuerClock,new SecureRandom(),""));
        assertThrows(IllegalStateException.class,()->control.resendVerificationEmail("ada@example.test"));
        assertFalse(consumed()); assertEquals(1,storedTokens().size());
        assertTrue(deliveredLinks.isEmpty());
    }
    @Test void twoConcurrentResendsLeaveOnlyTheLastLinkValid() throws Exception {
        seed(false);
        var executor=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        try {
            Callable<DeliveryResult> task=()->{start.await(); return control.resendVerificationEmail("ada@example.test");};
            var a=executor.submit(task); var b=executor.submit(task); start.countDown();
            assertEquals(DeliveryResult.SENT,a.get(20,TimeUnit.SECONDS));
            assertEquals(DeliveryResult.SENT,b.get(20,TimeUnit.SECONDS));
            assertEquals(3,storedTokens().size());
            assertEquals(1,storedTokens().stream().filter(token -> token.checkValidity()==TokenValidity.VALID).count());
        } finally {start.countDown(); executor.shutdownNow();}
    }
    @Test void verificationAndResendSerializeOnTheSameRegistration() throws Exception {
        seed(false);
        var executor=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        try {
            var verification=executor.submit(()->{start.await(); return control.verifyEmail(raw).status();});
            var resend=executor.submit(()->{start.await(); return control.resendVerificationEmail("ada@example.test");});
            start.countDown();
            var verified=verification.get(20,TimeUnit.SECONDS); var sent=resend.get(20,TimeUnit.SECONDS);
            if (sent==DeliveryResult.SENT) {
                assertEquals(INVALID_LINK,verified); assertEquals(0,countUsers());
            } else {
                assertEquals(DeliveryResult.RESEND_NOT_AVAILABLE,sent);
                assertEquals(VERIFICATION_SUCCESSFUL,verified); assertEquals(1,countUsers());
            }
        } finally {start.countDown(); executor.shutdownNow();}
    }
    @Test void credentialsValidateAgainstTheHashPersistedByRegistrationAndVerification() {
        seed(false);
        String hash = transactions.execute(status -> entities.find(PendingRegistration.class,"ada@example.test").getPasswordHash());
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail(raw).status());
        var configuration=new CredentialConfiguration();
        var manager=configuration.credentialAuthenticationManager(configuration.credentialAuthenticationProvider(
                new RegistryUserDetailsService(registry),PasswordEncoderFactories.createDelegatingPasswordEncoder()));
        var login=new LoginControl(manager);
        var outcome=transactions.execute(status -> login.validateCredentials(" ADA@example.test ","secret"));
        assertEquals(CredentialValidationResult.Status.VALID_CREDENTIALS,outcome.status());
        assertEquals(AccountStatus.PENDING,outcome.accountContext().accountStatus());
        assertEquals(CredentialValidationResult.Status.INVALID_CREDENTIALS,
                transactions.execute(status -> login.validateCredentials("ada@example.test","wrong-secret")).status());
        String accountHash=transactions.execute(status -> entities.createQuery("select u.passwordHash from User u where u.email = 'ada@example.test'",String.class).getSingleResult());
        assertEquals(hash,accountHash);
        assertNull(org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());
    }
}
