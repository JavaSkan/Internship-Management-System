package Internship.Management.System.offer;

import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.application.Application;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false, properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true",
        "spring.sql.init.mode=never"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "IMS_OFFER_TEST_DB_URL",
        matches = "jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1)(?::\\d+)?/ims_offer_test"
)
class OfferRepositoryTest {
    private static final String TEST_SCHEMA = "m4_offer_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private OfferRepository repository;

    @Autowired
    private EntityManager entityManager;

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
        var offer = publishedOffer(persistCompany(1L), persistRecruiter());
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
        var recruiter = persistRecruiter();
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
        var author = persistRecruiter();
        var assignee = persistRecruiter();

        var reassigned = publishedOffer(company, author);
        reassigned.reassignTo(assignee);
        repository.save(reassigned);
        var stillAssignedToAuthor = repository.save(publishedOffer(company, author));
        var anotherCompanyOffer = repository.saveAndFlush(publishedOffer(otherCompany, assignee));
        entityManager.clear();

        assertThat(repository.findByAssignedRecruiter_UserId(assignee.getUserId()))
                .extracting(InternshipOffer::getOfferId)
                .containsExactlyInAnyOrder(reassigned.getOfferId(), anotherCompanyOffer.getOfferId());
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
        var recruiter = persistRecruiter();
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
        var recruiter = persistRecruiter();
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
        var recruiter = persistRecruiter();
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
        var recruiter = persistRecruiter();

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
        var recruiter = persistRecruiter();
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

    private Company persistCompany(Long companyId) {
        var company = new Company();
        company.setCompanyId(companyId);
        entityManager.persist(company);
        return company;
    }

    private CompanyRecruiter persistRecruiter() {
        var recruiter = new CompanyRecruiter();
        recruiter.setUserId(UUID.randomUUID());
        entityManager.persist(recruiter);
        return recruiter;
    }

    private InternshipOffer publishedOffer(Company company, CompanyRecruiter recruiter) {
        var details = new OfferDetails();
        details.setTitle("Backend internship");
        details.setDescription("Build repository queries.");
        details.setRequirements("Basic Java knowledge.");
        details.setLocation("Tunis");
        details.setInternshipType(InternshipType.PFE);
        details.setStartDate(LocalDate.now().plusDays(1));
        details.setEndDate(details.getStartDate().plusMonths(3));

        var offer = new InternshipOffer(details, recruiter, company);
        offer.publish();
        return offer;
    }
}
