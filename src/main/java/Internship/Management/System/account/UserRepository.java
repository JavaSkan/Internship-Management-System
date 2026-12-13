package Internship.Management.System.account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
public interface UserRepository extends JpaRepository<User, UUID> {
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    @Query("select u.accountStatus from User u where u.userId = :userId and u.emailVerified = true")
    Optional<AccountStatus> findVerifiedAccountStatus(UUID userId);
    @Query(value = "select user_id from ims_users where user_id = :id for update", nativeQuery = true)
    Optional<UUID> lockUser(UUID id);
    @Query("""
            select r from CompanyRecruiter r where r.company.companyId = :companyId
            and r.emailVerified = true and r.accountStatus = Internship.Management.System.account.AccountStatus.ACTIVE
            order by r.userId
            """)
    List<CompanyRecruiter> findEligibleRecruiters(Long companyId);
}
