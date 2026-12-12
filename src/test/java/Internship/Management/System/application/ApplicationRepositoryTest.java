package Internship.Management.System.application;

import Internship.Management.System.account.User;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.succession.SuccessionRequest;
import Internship.Management.System.document.Document;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.internship.InternshipRepository;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ApplicationRepositoryTest {
    @Test
    void validatesApplicationMappingsAndRepositoryQueriesWithoutConnectingToADatabase() {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try (var factory = new MetadataSources(registry).addAnnotatedClass(Application.class).addAnnotatedClass(Internship.class)
                .addAnnotatedClass(User.class)
                .addAnnotatedClass(Student.class)
                .addAnnotatedClass(Administrator.class)
                .addAnnotatedClass(CompanyAdmin.class)
                .addAnnotatedClass(CompanyRecruiter.class)
                .addAnnotatedClass(UniversityAdmin.class)
                .addAnnotatedClass(Company.class)
                .addAnnotatedClass(University.class)
                .addAnnotatedClass(SuccessionRequest.class)
                .addAnnotatedClass(Document.class)
                .addAnnotatedClass(InternshipOffer.class)
                .buildMetadata().buildSessionFactory();
             var entityManager = factory.createEntityManager()) {
            var repositories = new JpaRepositoryFactory(entityManager);
            assertDoesNotThrow(() -> repositories.getRepository(ApplicationRepository.class));
            assertDoesNotThrow(() -> repositories.getRepository(InternshipRepository.class));
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
