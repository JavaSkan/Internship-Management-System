package Internship.Management.System.application;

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
        try (var factory = new MetadataSources(registry).addAnnotatedClass(Application.class)
                .buildMetadata().buildSessionFactory();
             var entityManager = factory.createEntityManager()) {
            assertDoesNotThrow(() -> new JpaRepositoryFactory(entityManager).getRepository(ApplicationRepository.class));
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
