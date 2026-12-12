package Internship.Management.System.application;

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
