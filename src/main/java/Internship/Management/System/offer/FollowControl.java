package Internship.Management.System.offer;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.access.AccountPrincipal;
import Internship.Management.System.organization.Company;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.security.Principal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** SD11 company following. Company owns the follower relationship used by offer publication. */
@Service
public class FollowControl {
    public record CompanyPage(String name, String industry, String description, boolean following) { }
    private final UserRepository users;
    private final EntityManager entities;

    public FollowControl(UserRepository users, EntityManager entities) {
        this.users = users;
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    public boolean isFollowing(Principal principal, long companyId) {
        Student student = requireStudent(principal);
        requireCompany(companyId, LockModeType.NONE);
        return follows(student, companyId);
    }

    @Transactional(readOnly = true)
    public CompanyPage companyPage(Principal principal, long companyId) {
        Student student = requireStudent(principal);
        var data = requireCompany(companyId, LockModeType.NONE).getPageData();
        return new CompanyPage(data.name(), data.industry(), data.description(), follows(student, companyId));
    }

    private boolean follows(Student student, long companyId) {
        return entities.createQuery("""
                        select count(s) from Company c join c.followers s
                        where c.companyId = :companyId and s.userId = :studentId
                        """, Long.class)
                .setParameter("companyId", companyId)
                .setParameter("studentId", student.getUserId())
                .getSingleResult() > 0;
    }

    @Transactional
    public void follow(Principal principal, long companyId) {
        Student student = requireStudent(principal);
        requireCompany(companyId, LockModeType.PESSIMISTIC_WRITE).addFollower(student);
    }

    @Transactional
    public void unfollow(Principal principal, long companyId) {
        Student student = requireStudent(principal);
        requireCompany(companyId, LockModeType.PESSIMISTIC_WRITE).removeFollower(student);
    }

    private Student requireStudent(Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) throw signInRequired();
        User account = findAccount(principal).orElseThrow(FollowControl::signInRequired);
        if (account instanceof Student student && student.getEmailVerified()
                && (student.getAccountStatus() == AccountStatus.PENDING || student.getAccountStatus() == AccountStatus.ACTIVE)) {
            return student;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only eligible email-verified students can follow companies.");
    }

    private Optional<User> findAccount(Principal principal) {
        if (principal instanceof Authentication authentication && authentication.getPrincipal() instanceof AccountPrincipal account) {
            return users.findById(account.getUserId());
        }
        String name = principal.getName();
        if (name.contains("@")) return users.findByEmailIgnoreCase(name);
        UUID id;
        try {
            id = UUID.fromString(name);
        } catch (IllegalArgumentException invalidId) {
            return Optional.empty();
        }
        return users.findById(id);
    }

    private Company requireCompany(long companyId, LockModeType lock) {
        if (companyId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A positive company ID is required.");
        Company company = entities.find(Company.class, companyId, lock);
        if (company == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found.");
        return company;
    }

    private static ResponseStatusException signInRequired() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to follow companies.");
    }
}
