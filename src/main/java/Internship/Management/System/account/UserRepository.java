package Internship.Management.System.account;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    @Query("""
            select recruiter from CompanyRecruiter recruiter
            where recruiter.company.companyId = :companyId
              and recruiter.accountStatus = Internship.Management.System.account.AccountStatus.ACTIVE
              and recruiter.emailVerified = true
            order by recruiter.userId
            """)
    List<CompanyRecruiter> findEligibleRecruiters(@Param("companyId") Long companyId);

    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCase(String email);

    @Query(value = "select user_id from ims_users where user_id = :id for update", nativeQuery = true)
    Optional<UUID> lockUser(@Param("id") UUID id);
}
