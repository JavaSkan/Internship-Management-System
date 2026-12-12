package Internship.Management.System.application;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository extends JpaRepository<Application, Long> {
    List<Application> findByStudentIdOrderBySubmittedAtDesc(UUID studentId);
    List<Application> findByStudentIdAndStatusOrderBySubmittedAtDesc(UUID studentId, ApplicationStatus status);
    List<Application> findByOfferIdInOrderBySubmittedAtDesc(Collection<Long> offerIds);
    List<Application> findByUniversityAtSubmissionIdAndStatusOrderBySubmittedAtDesc(long universityId, ApplicationStatus status);
    boolean existsByStudentIdAndOfferIdAndStatusNot(UUID studentId, long offerId, ApplicationStatus status);
    boolean existsByOfferId(long offerId);
    boolean existsByOfferIdAndStatus(long offerId, ApplicationStatus status);
    @Query("select count(a) > 0 from Application a join a.submittedDocuments d where key(d) = :documentId")
    boolean referencesDocument(long documentId);
    @Query("select a.applicationId from Application a join a.submittedDocuments d where key(d) = :documentId")
    List<Long> applicationIdsForDocument(long documentId);

    interface TransitionKey {
        UUID getStudentId();
        long getOfferId();
    }

    @Query("select a.studentId as studentId, a.offerId as offerId from Application a where a.applicationId = :id")
    Optional<TransitionKey> findTransitionKey(long id);

    @Query(value = "select user_id from ims_users where user_id = :id for update", nativeQuery = true)
    Optional<UUID> lockStudent(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.applicationId = :id")
    Optional<Application> findForUpdate(long id);

    @Query("""
            select count(a) > 0 from Application a
            where a.studentId = :studentId and a.status = :status
              and a.reservedStartDate <= :end and a.reservedEndDate >= :start
            """)
    boolean hasOverlappingReservation(UUID studentId, ApplicationStatus status, LocalDate start, LocalDate end);

    @Query("select a.applicationId from Application a where a.offerId = :offerId order by a.applicationId")
    List<Long> idsForOffer(long offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Application> findByStudentId(UUID studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Application> findByAcceptedBy(UUID recruiterId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Application> findByUniversityAtSubmissionId(long universityId);
}
