package Internship.Management.System.account.registration;
import Internship.Management.System.account.*;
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
import java.time.Clock;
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
    private final String raw="A".repeat(43);
    @BeforeEach void setup() {
        var configuration=new Configuration()
                .setProperty("hibernate.connection.driver_class","org.h2.Driver")
                .setProperty("hibernate.connection.url","jdbc:h2:mem:"+UUID.randomUUID()+";LOCK_TIMEOUT=10000")
                .setProperty("hibernate.hbm2ddl.auto","create-drop");
        for (Class<?> type:List.of(User.class,Administrator.class,Student.class,CompanyRecruiter.class,
                CompanyAdmin.class,UniversityAdmin.class,PendingRegistration.class,VerificationToken.class,
                InstitutionalReviewRequest.class,SuccessionRequest.class)) configuration.addAnnotatedClass(type);
        factory=configuration.buildSessionFactory();
        var manager=new JpaTransactionManager(factory);
        transactions=new TransactionTemplate(manager);
        entities=SharedEntityManagerCreator.createSharedEntityManager(factory);
        var repositories=new JpaRepositoryFactory(entities);
        var tokens=repositories.getRepository(VerificationTokenRepository.class);
        var organizations=mock(IOrganizationManagement.class);
        var university = new University();
        when(organizations.findUniversity(1L)).thenReturn(university);
        var incumbent = new UniversityAdmin(new ProfileData("Current", "Admin", "incumbent@example.test", null),
                PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("secret"), true, university);
        incumbent.setAccountStatus(AccountStatus.ACTIVE);
        when(organizations.getUniversityAdministrator(1L)).thenReturn(incumbent);
        var registry=new AccountRegistry(repositories.getRepository(UserRepository.class),
                repositories.getRepository(PendingRegistrationRepository.class),
                PasswordEncoderFactories.createDelegatingPasswordEncoder(),entities,tokens,organizations);
        control=new VerificationControl(registry,tokens,Clock.systemUTC(),manager);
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
    private long countUsers() { return transactions.execute(status->entities.createQuery("select count(u) from User u",Long.class).getSingleResult()); }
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
}
