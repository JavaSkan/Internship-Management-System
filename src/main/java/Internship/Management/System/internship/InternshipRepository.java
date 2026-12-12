package Internship.Management.System.internship;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InternshipRepository extends JpaRepository<Internship, Long> {
    Optional<Internship> findByApplicationId(long applicationId);

    List<Internship> findByStudentIdOrderByStartDateDesc(UUID studentId);

    List<Internship> findByCompanyIdOrderByStartDateDesc(long companyId);

    List<Internship> findByUniversityIdOrderByStartDateDesc(long universityId);

    List<Internship> findByCompanyIdAndAssignedRecruiterIdOrderByStartDateDesc(long companyId, UUID recruiterId);

    boolean existsByStudentIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            UUID studentId, InternshipStatus status, LocalDate latestStart, LocalDate earliestEnd);

    @Modifying
    @Query(value = """
            insert into internships (application_id, student_id, company_id, university_id, offer_id,
                                     assigned_recruiter_id, subject, start_date, end_date, confirmed_at, status)
            values (:#{#a.applicationId()}, :#{#a.studentId()}, :#{#a.companyId()}, :#{#a.universityId()},
                    :#{#a.offerId()}, :#{#a.assignedRecruiterId()}, :#{#a.subject()},
                    :#{#a.reservedStart()}, :#{#a.reservedEnd()}, current_timestamp, 'CONFIRMED')
            on conflict (application_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("a") IInternshipManagement.ApprovedApplication application);
}
