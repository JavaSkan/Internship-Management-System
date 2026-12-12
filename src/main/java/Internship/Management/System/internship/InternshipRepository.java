package Internship.Management.System.internship;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InternshipRepository extends JpaRepository<Internship, Long> {
    Optional<Internship> findByApplication_ApplicationId(long applicationId);
    List<Internship> findByApplication_StudentIdOrderByStartDateDesc(UUID studentId);
    List<Internship> findByApplication_UniversityAtSubmissionIdOrderByStartDateDesc(long universityId);
    List<Internship> findByApplication_OfferIdInOrderByStartDateDesc(Collection<Long> offerIds);

    @Query("""
            select count(i) > 0 from Internship i
            where i.application.studentId = :studentId and i.status = :status
              and i.startDate <= :end and i.endDate >= :start
            """)
    boolean overlaps(UUID studentId, InternshipStatus status, LocalDate start, LocalDate end);

    @Query("""
            select count(i) > 0 from Internship i
            where i.application.universityAtSubmissionId = :universityId and i.status = :status
              and i.startDate <= :today and i.endDate >= :today
            """)
    boolean hasOngoingForUniversity(long universityId, InternshipStatus status, LocalDate today);

    @Query("""
            select count(i) > 0 from Internship i
            where i.application.offerId in :offerIds and i.status = :status
              and i.startDate <= :today and i.endDate >= :today
            """)
    boolean hasOngoingForOffers(Collection<Long> offerIds, InternshipStatus status, LocalDate today);

    @Query("select i.application.offerId from Internship i where i.internshipId = :id")
    Optional<Long> findOfferId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Internship i where i.internshipId = :id")
    Optional<Internship> findForUpdate(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Internship> findByApplication_StudentIdOrderByInternshipId(UUID studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Internship> findByApplication_UniversityAtSubmissionIdOrderByInternshipId(long universityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Internship> findByApplication_OfferIdInOrderByInternshipId(Collection<Long> offerIds);
}
