package Internship.Management.System.account;

import Internship.Management.System.account.registration.PendingRegistration;
import Internship.Management.System.account.registration.VerificationToken;
import Internship.Management.System.account.registration.InstitutionalReviewRequest;
import Internship.Management.System.organization.succession.SuccessionRequest;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.boot.spi.MetadataImplementor;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UserMappingTest {
    @Test void hibernateValidatesTheHierarchyWithoutDatabaseAccessOrSchemaGeneration() {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try {
            var metadata = (MetadataImplementor) new MetadataSources(registry)
                    .addAnnotatedClass(User.class).addAnnotatedClass(Administrator.class)
                    .addAnnotatedClass(Student.class).addAnnotatedClass(CompanyRecruiter.class)
                    .addAnnotatedClass(CompanyAdmin.class).addAnnotatedClass(UniversityAdmin.class)
                    .addAnnotatedClass(PendingRegistration.class).addAnnotatedClass(VerificationToken.class)
                    .addAnnotatedClass(InstitutionalReviewRequest.class).addAnnotatedClass(SuccessionRequest.class)
                    .addAnnotatedClass(Internship.Management.System.organization.Company.class)
                    .addAnnotatedClass(Internship.Management.System.organization.University.class)
                    .addAnnotatedClass(Internship.Management.System.document.Document.class)
                    .addAnnotatedClass(Internship.Management.System.application.Application.class)
                    .addAnnotatedClass(Internship.Management.System.internship.Internship.class)
                    .addAnnotatedClass(Internship.Management.System.offer.InternshipOffer.class)
                    .buildMetadata();
            assertDoesNotThrow(metadata::validate);
            assertEquals(16, metadata.getEntityBindings().size());
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
