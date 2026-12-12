package Internship.Management.System.account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
public interface UserRepository extends JpaRepository<User, UUID> {
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCase(String email);

    @Query("select account.accountStatus from User account where account.userId = :userId")
    Optional<AccountStatus> findAccountStatus(@Param("userId") UUID userId);

    // Lock the shared row without a FOR UPDATE on the nullable sides of JOINED inheritance.
    @Query(value = "select user_id from ims_users where user_id = :userId for update", nativeQuery = true)
    Optional<UUID> lockAccountForDecision(@Param("userId") UUID userId);

    @Query("""
            select applicant
            from InstitutionalReviewRequest request
            join request.applicant applicant
            where request.organizationId = :organizationId
              and request.accountType = :memberType
              and type(applicant) = :memberClass
              and applicant.registrationOrganizationId = request.organizationId
              and applicant.registrationMode = EXISTING_ORGANIZATION
              and applicant.accountStatus = PENDING
              and applicant.emailVerified = true
            """)
    List<User> findPendingInstitutionalMembers(@Param("organizationId") Long organizationId,
                                              @Param("memberType") UserType memberType,
                                              @Param("memberClass") Class<? extends User> memberClass);
}
