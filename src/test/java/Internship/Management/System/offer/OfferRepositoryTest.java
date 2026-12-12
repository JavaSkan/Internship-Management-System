package Internship.Management.System.offer;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationStatus;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.INotificationManagement.OfferEvent;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static Internship.Management.System.offer.OfferTestAccounts.activeAdmin;
import static Internship.Management.System.offer.OfferTestAccounts.activeStudent;
import static Internship.Management.System.offer.OfferTestAccounts.recruiter;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@DataJpaTest(showSql = false, properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true",
        "spring.sql.init.mode=never"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({OfferControl.class, OfferNotificationListener.class})
@EnabledIfEnvironmentVariable(
        named = "IMS_OFFER_TEST_DB_URL",
        matches = "jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1)(?::\\d+)?/ims_offer_test"
)
class OfferRepositoryTest {
    private static final String TEST_SCHEMA = "m4_offer_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private OfferRepository repository;

    @Autowired
    private UserRepository users;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private IOfferManagement control;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private INotificationManagement notifications;

    @DynamicPropertySource
    static void useIsolatedDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("IMS_OFFER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> Objects.requireNonNull(
                System.getenv("IMS_OFFER_TEST_DB_USERNAME"), "Set IMS_OFFER_TEST_DB_USERNAME."));
        registry.add("spring.datasource.password", () -> Objects.requireNonNull(
                System.getenv("IMS_OFFER_TEST_DB_PASSWORD"), "Set IMS_OFFER_TEST_DB_PASSWORD."));
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> TEST_SCHEMA);
    }

    @Test
    void savesAndReloadsOfferWithGeneratedIdAndStringEnums() {
        var company = persistCompany(1L);
        var offer = publishedOffer(company, persistActiveRecruiter(company));
        assertThat(offer.getOfferId()).isNull();

        Long offerId = repository.saveAndFlush(offer).getOfferId();
        assertThat(offerId).isNotNull();
        entityManager.clear();

        var saved = repository.findById(offerId).orElseThrow();
        assertThat(saved.getTitle()).isEqualTo("Backend internship");
        assertThat(saved.getStatus()).isEqualTo(OfferStatus.OPEN);
        assertThat(saved.getInternshipType()).isEqualTo(InternshipType.PFE);

        Object[] storedEnums = (Object[]) entityManager.createNativeQuery(
                        "select status, internship_type from " + TEST_SCHEMA + ".internship_offer where offer_id = :id")
                .setParameter("id", offerId)
                .getSingleResult();
        assertThat(storedEnums).containsExactly("OPEN", "PFE");
    }

    @Test
    void findsOffersByStatus() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        var open = repository.save(publishedOffer(company, recruiter));
        var closed = publishedOffer(company, recruiter);
        closed.close();
        repository.saveAndFlush(closed);
        entityManager.clear();

        assertThat(repository.findByStatus(OfferStatus.OPEN))
                .extracting(InternshipOffer::getOfferId).containsExactly(open.getOfferId());
        assertThat(repository.findByStatus(OfferStatus.CLOSED))
                .extracting(InternshipOffer::getOfferId).containsExactly(closed.getOfferId());
    }

    @Test
    void findsOffersByCurrentAssigneeAndCompany() {
        var company = persistCompany(1L);
        var otherCompany = persistCompany(2L);
        var author = persistActiveRecruiter(company);
        var assignee = persistActiveRecruiter(company);
        var otherRecruiter = persistActiveRecruiter(otherCompany);

        var reassigned = publishedOffer(company, author);
        reassigned.reassignTo(assignee);
        repository.save(reassigned);
        var stillAssignedToAuthor = repository.save(publishedOffer(company, author));
        var anotherCompanyOffer = repository.saveAndFlush(publishedOffer(otherCompany, otherRecruiter));
        entityManager.clear();

        assertThat(repository.findByAssignedRecruiter_UserId(assignee.getUserId()))
                .extracting(InternshipOffer::getOfferId)
                .containsExactly(reassigned.getOfferId());
        assertThat(repository.findByAssignedRecruiter_UserId(otherRecruiter.getUserId()))
                .extracting(InternshipOffer::getOfferId).containsExactly(anotherCompanyOffer.getOfferId());
        assertThat(repository.findByAssignedRecruiter_UserId(author.getUserId()))
                .extracting(InternshipOffer::getOfferId).containsExactly(stillAssignedToAuthor.getOfferId());
        assertThat(repository.findByCompany_CompanyId(company.getCompanyId()))
                .extracting(InternshipOffer::getOfferId)
                .containsExactlyInAnyOrder(reassigned.getOfferId(), stillAssignedToAuthor.getOfferId());

        var saved = repository.findById(reassigned.getOfferId()).orElseThrow();
        assertThat(saved.getOriginalAuthor().getUserId()).isEqualTo(author.getUserId());
    }

    @Test
    void discoversOnlyOpenOffersLinkedToCompanies() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        var open = repository.save(publishedOffer(company, recruiter));

        var closed = publishedOffer(company, recruiter);
        closed.close();
        repository.save(closed);

        var companyLess = publishedOffer(company, recruiter);
        companyLess.setCompany(null);
        repository.save(companyLess);

        Long archivedId = repository.saveAndFlush(publishedOffer(company, recruiter)).getOfferId();
        // Seed the archived state directly while the archival workflow is pending.
        entityManager.createQuery("update InternshipOffer offer set offer.status = :status where offer.offerId = :id")
                .setParameter("status", OfferStatus.ARCHIVED)
                .setParameter("id", archivedId)
                .executeUpdate();
        entityManager.clear();

        assertThat(repository.findOpenOffers())
                .extracting(InternshipOffer::getOfferId).containsExactly(open.getOfferId());
    }

    @Test
    void detachingHistoricalReferencesPreservesApplicationsAndReposts() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        var offer = repository.saveAndFlush(publishedOffer(company, recruiter));
        var application = new Application();
        application.setApplicationId(1L);
        application.setOffer(offer);
        entityManager.persist(application);
        var university = new University();
        university.setUniversityId(1L);
        university.getRepostedOffers().add(offer);
        entityManager.persist(university);

        offer.setCompany(null);
        offer.setOriginalAuthor(null);
        offer.setAssignedRecruiter(null);
        repository.flush();
        entityManager.clear();

        var saved = repository.findById(offer.getOfferId()).orElseThrow();
        assertThat(saved.getCompany()).isNull();
        assertThat(saved.getOriginalAuthor()).isNull();
        assertThat(saved.getAssignedRecruiter()).isNull();
        assertThat(saved.getApplications()).extracting(Application::getApplicationId).containsExactly(1L);
        assertThat(saved.getRepostingUniversities()).extracting(University::getUniversityId).containsExactly(1L);
        assertThat(entityManager.find(Company.class, company.getCompanyId())).isNotNull();
        assertThat(entityManager.find(CompanyRecruiter.class, recruiter.getUserId())).isNotNull();
    }

    @Test
    void deletingAnUnreferencedOfferPreservesItsCompanyAndRecruiter() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        Long offerId = repository.saveAndFlush(publishedOffer(company, recruiter)).getOfferId();

        repository.deleteById(offerId);
        repository.flush();
        entityManager.clear();

        assertThat(repository.findById(offerId)).isEmpty();
        assertThat(entityManager.find(Company.class, company.getCompanyId())).isNotNull();
        assertThat(entityManager.find(CompanyRecruiter.class, recruiter.getUserId())).isNotNull();
    }

    @Test
    void combinesKeywordTypeAndLocationAndExcludesUnavailableOffers() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);

        var match = publishedOffer(company, recruiter);
        match.setDescription("Build the platform");
        match.setLocation(" Tunis ");
        repository.save(match);

        var otherType = publishedOffer(company, recruiter);
        otherType.setTitle("Platform internship");
        otherType.setInternshipType(InternshipType.INTERNSHIP);
        repository.save(otherType);

        var otherCity = publishedOffer(company, recruiter);
        otherCity.setTitle("Platform internship");
        otherCity.setLocation("Sfax");
        repository.save(otherCity);
        repository.save(publishedOffer(company, recruiter));

        var closed = publishedOffer(company, recruiter);
        closed.setTitle("Platform internship");
        closed.close();
        repository.save(closed);

        var detached = publishedOffer(company, recruiter);
        detached.setTitle("Platform internship");
        detached.setCompany(null);
        repository.save(detached);

        var archived = publishedOffer(company, recruiter);
        archived.setTitle("Platform internship");
        Long archivedId = repository.saveAndFlush(archived).getOfferId();
        entityManager.createQuery("update InternshipOffer offer set offer.status = :status where offer.offerId = :id")
                .setParameter("status", OfferStatus.ARCHIVED)
                .setParameter("id", archivedId)
                .executeUpdate();
        entityManager.clear();

        assertThat(repository.findMatchingOpenOffers("%PLATFORM%", InternshipType.PFE, "tunis"))
                .extracting(InternshipOffer::getOfferId).containsExactly(match.getOfferId());
        assertThat(repository.findMatchingOpenOffers(null, InternshipType.INTERNSHIP, null))
                .extracting(InternshipOffer::getOfferId).containsExactly(otherType.getOfferId());
    }

    @Test
    void findsLiteralKeywordInRequirementsWithoutOptionalFilters() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        var literal = publishedOffer(company, recruiter);
        literal.setRequirements("Experience with A_B and 100% coverage");
        repository.save(literal);

        var wildcardLookalike = publishedOffer(company, recruiter);
        wildcardLookalike.setRequirements("Experience with AxB and 1000 coverage");
        repository.saveAndFlush(wildcardLookalike);
        entityManager.clear();

        assertThat(repository.findMatchingOpenOffers("%a!_b and 100!%%", null, null))
                .extracting(InternshipOffer::getOfferId).containsExactly(literal.getOfferId());
        assertThat(repository.findMatchingOpenOffers("%unmatched%", null, null)).isEmpty();
    }

    @Test
    void archivesAcrossTablesAndRetainsApprovedHistory() {
        var company = persistCompany(1L);
        var recruiter = persistActiveRecruiter(company);
        var offer = repository.save(publishedOffer(company, recruiter));
        persistApplication(10L, offer, ApplicationStatus.STUDENT_CONFIRMED)
                .reserveDates(offer.getStartDate(), offer.getEndDate());
        persistApplication(11L, offer, ApplicationStatus.APPROVED);
        var university = new University();
        university.setUniversityId(1L);
        university.getRepostedOffers().add(offer);
        entityManager.persist(university);
        entityManager.flush();
        entityManager.clear();

        assertThat(control.deleteOffer(recruiter.getUserId()::toString, offer.getOfferId(), true))
                .isEqualTo(IOfferManagement.Removal.ARCHIVED);
        entityManager.flush();
        entityManager.clear();

        var archived = repository.findById(offer.getOfferId()).orElseThrow();
        assertThat(archived.getStatus()).isEqualTo(OfferStatus.ARCHIVED);
        assertThat(archived.getApplications()).hasSize(2);
        var cancelled = entityManager.find(Application.class, 10L);
        assertThat(cancelled.getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(cancelled.getReservedStartDate()).isNull();
        assertThat(cancelled.getReservedEndDate()).isNull();
        assertThat(entityManager.find(Application.class, 11L).getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(entityManager.find(University.class, 1L).getRepostedOffers()).isEmpty();
        assertThat(repository.findOpenOffers()).isEmpty();
    }

    @Test
    void accountAndCompanyCleanupPersistNullableReferencesAndRemoveReposts() {
        var company = persistCompany(1L);
        var departing = persistActiveRecruiter(company);
        var remaining = persistActiveRecruiter(company);
        var retained = publishedOffer(company, departing);
        retained.reassignTo(remaining);
        repository.save(retained);
        var disposable = publishedOffer(company, departing);
        disposable.setOriginalAuthor(null);
        repository.save(disposable);
        persistApplication(10L, retained, ApplicationStatus.APPROVED);
        var university = new University();
        university.setUniversityId(1L);
        university.getRepostedOffers().addAll(List.of(retained, disposable));
        entityManager.persist(university);
        entityManager.flush();
        entityManager.clear();

        control.detachRecruiterReferences(departing.getUserId());
        entityManager.flush();
        entityManager.clear();
        assertThat(repository.findById(retained.getOfferId()).orElseThrow().getOriginalAuthor()).isNull();
        assertThat(repository.findById(retained.getOfferId()).orElseThrow().getAssignedRecruiter().getUserId())
                .isEqualTo(remaining.getUserId());
        assertThat(repository.findById(disposable.getOfferId()).orElseThrow().getAssignedRecruiter()).isNull();
        control.removeCompanyOffers(1L);
        entityManager.flush();
        entityManager.clear();

        var historical = repository.findById(retained.getOfferId()).orElseThrow();
        assertThat(historical.getStatus()).isEqualTo(OfferStatus.ARCHIVED);
        assertThat(historical.getCompany()).isNull();
        assertThat(historical.getAssignedRecruiter()).isNull();
        assertThat(repository.findById(disposable.getOfferId())).isEmpty();
        assertThat(entityManager.find(Application.class, 10L).getOffer().getOfferId()).isEqualTo(retained.getOfferId());
        assertThat(entityManager.find(University.class, 1L).getRepostedOffers()).isEmpty();
    }

    @Test
    void reloadsMembershipAndLimitsReassignmentOptionsToEligibleCompanyRecruiters() {
        var admin = activeAdmin();
        entityManager.persist(admin);
        var company = persistCompany(1L);
        company.assignAdministrator(admin);
        var otherCompany = persistCompany(2L);
        var eligible = persistActiveRecruiter(company);
        persistActiveRecruiter(otherCompany);
        var pending = recruiter(company, true);
        pending.setAccountStatus(AccountStatus.PENDING);
        entityManager.persist(pending);
        var rejected = recruiter(company, true);
        rejected.setAccountStatus(AccountStatus.REJECTED);
        entityManager.persist(rejected);
        entityManager.persist(recruiter(company, false));

        var university = new University();
        university.setUniversityId(1L);
        entityManager.persist(university);
        var student = activeStudent(university);
        entityManager.persist(student);
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.find(CompanyRecruiter.class, eligible.getUserId()).getCompany().getCompanyId())
                .isEqualTo(company.getCompanyId());
        assertThat(entityManager.find(Student.class, student.getUserId()).getUniversity().getUniversityId())
                .isEqualTo(university.getUniversityId());
        assertThat(entityManager.find(CompanyAdmin.class, admin.getUserId()).getCompany().getCompanyId())
                .isEqualTo(company.getCompanyId());
        assertThat(users.findEligibleRecruiters(company.getCompanyId())).extracting(User::getUserId)
                .containsExactly(eligible.getUserId());
        assertThat(control.getReassignmentOptions(admin.getUserId()::toString).recruiterIds())
                .containsExactly(eligible.getUserId());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void batchAssignmentsAndNotificationsRespectTheDatabaseCommitBoundary() {
        var transaction = new TransactionTemplate(transactionManager);
        var company = new Company();
        company.setCompanyId(901L);
        var admin = activeAdmin();
        company.assignAdministrator(admin);
        var original = recruiter(company, true);
        var target = recruiter(company, true);
        var ids = transaction.execute(status -> {
            entityManager.persist(admin);
            entityManager.persist(company);
            entityManager.persist(original);
            entityManager.persist(target);
            return List.of(repository.save(publishedOffer(company, original)).getOfferId(),
                    repository.save(publishedOffer(company, original)).getOfferId());
        });

        try {
            var options = control.getReassignmentOptions(admin.getUserId()::toString);
            assertThat(options.recruiterIds()).containsExactlyInAnyOrder(original.getUserId(), target.getUserId());
            assertThat(options.offers()).extracting(OfferView::offerId).containsExactlyInAnyOrderElementsOf(ids);
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                control.reassignOffers(admin.getUserId()::toString, ids, target.getUserId());
                repository.flush();
                verifyNoInteractions(notifications);
                throw new IllegalStateException("rollback batch");
            })).hasMessage("rollback batch");
            verifyNoInteractions(notifications);
            assertThat(repository.findAllById(ids)).extracting(InternshipOffer::getAssignedRecruiter)
                    .extracting(User::getUserId).containsExactly(original.getUserId(), original.getUserId());

            control.reassignOffers(admin.getUserId()::toString, ids, target.getUserId());
            assertThat(repository.findAllById(ids)).extracting(InternshipOffer::getAssignedRecruiter)
                    .extracting(User::getUserId).containsExactly(target.getUserId(), target.getUserId());
            assertThat(repository.findAllById(ids)).extracting(InternshipOffer::getOriginalAuthor)
                    .extracting(User::getUserId).containsExactly(original.getUserId(), original.getUserId());
            verify(notifications).notifyUser(target.getUserId(), OfferEvent.OFFERS_REASSIGNED, ids);
        } finally {
            transaction.executeWithoutResult(status -> {
                repository.deleteAllById(ids);
                entityManager.remove(entityManager.find(CompanyRecruiter.class, original.getUserId()));
                entityManager.remove(entityManager.find(CompanyRecruiter.class, target.getUserId()));
                entityManager.remove(entityManager.find(Company.class, company.getCompanyId()));
                entityManager.remove(entityManager.find(CompanyAdmin.class, admin.getUserId()));
            });
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void publicationNotifiesCurrentFollowersOnceAfterCommitAndSkipsRollback() {
        var transaction = new TransactionTemplate(transactionManager);
        var company = new Company();
        company.setCompanyId(902L);
        var recruiter = recruiter(company, true);
        var university = new University();
        university.setUniversityId(902L);
        var follower = activeStudent(university);
        var formerFollower = activeStudent(university);
        transaction.executeWithoutResult(status -> {
            entityManager.persist(university);
            entityManager.persist(follower);
            entityManager.persist(formerFollower);
            company.addFollower(follower);
            company.addFollower(follower);
            company.addFollower(formerFollower);
            company.removeFollower(formerFollower);
            entityManager.persist(company);
            entityManager.persist(recruiter);
        });

        try {
            var details = validDetails();
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                control.publishOffer(recruiter.getUserId()::toString, details);
                verifyNoInteractions(notifications);
                throw new IllegalStateException("rollback publication");
            })).hasMessage("rollback publication");
            verifyNoInteractions(notifications);
            assertThat(repository.findByCompany_CompanyId(company.getCompanyId())).isEmpty();

            var saved = control.publishOffer(recruiter.getUserId()::toString, details);
            verify(notifications).notifyUser(follower.getUserId(), OfferEvent.OFFER_PUBLISHED, List.of(saved.offerId()));
            verifyNoMoreInteractions(notifications);
        } finally {
            transaction.executeWithoutResult(status -> {
                repository.deleteAll(repository.findByCompany_CompanyId(company.getCompanyId()));
                entityManager.remove(entityManager.find(CompanyRecruiter.class, recruiter.getUserId()));
                entityManager.remove(entityManager.find(Company.class, company.getCompanyId()));
                entityManager.remove(entityManager.find(Student.class, follower.getUserId()));
                entityManager.remove(entityManager.find(Student.class, formerFollower.getUserId()));
                entityManager.remove(entityManager.find(University.class, university.getUniversityId()));
            });
        }
    }

    private Application persistApplication(Long id, InternshipOffer offer, ApplicationStatus status) {
        var application = new Application();
        application.setApplicationId(id);
        application.setOffer(offer);
        application.setStatus(status);
        entityManager.persist(application);
        return application;
    }

    private CompanyRecruiter persistActiveRecruiter(Company company) {
        var member = recruiter(company, true);
        entityManager.persist(member);
        return member;
    }

    private Company persistCompany(Long companyId) {
        var company = new Company();
        company.setCompanyId(companyId);
        entityManager.persist(company);
        return company;
    }

    private InternshipOffer publishedOffer(Company company, CompanyRecruiter recruiter) {
        var offer = new InternshipOffer(validDetails(), recruiter, company);
        offer.publish();
        return offer;
    }

    private static OfferDetails validDetails() {
        var details = new OfferDetails();
        details.setTitle("Backend internship");
        details.setDescription("Build repository queries.");
        details.setRequirements("Basic Java knowledge.");
        details.setLocation("Tunis");
        details.setInternshipType(InternshipType.PFE);
        details.setStartDate(LocalDate.now().plusDays(1));
        details.setEndDate(details.getStartDate().plusMonths(3));

        return details;
    }
}
