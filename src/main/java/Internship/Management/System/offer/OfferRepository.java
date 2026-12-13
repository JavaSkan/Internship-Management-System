package Internship.Management.System.offer;

import Internship.Management.System.internship.InternshipType;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OfferRepository
        extends JpaRepository<InternshipOffer, Long> {

    List<InternshipOffer> findByStatus(OfferStatus status);

    List<InternshipOffer> findByAssignedRecruiter_UserId(
            UUID recruiterId);

    List<InternshipOffer> findByCompany_CompanyId(
            Long companyId);

    @EntityGraph(attributePaths = "company")
    Slice<InternshipOffer> findByCompany_CompanyId(Long companyId, Pageable page);

    @EntityGraph(attributePaths = "company")
    Slice<InternshipOffer> findByAssignedRecruiter_UserIdAndCompany_CompanyId(
            UUID recruiterId, Long companyId, Pageable page);

    List<InternshipOffer> findByRepostingUniversities_UniversityId(
            Long universityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select offer from InternshipOffer offer
            where offer.offerId = :id
            """)
    Optional<InternshipOffer> findForUpdate(
            @Param("id") Long offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select offer from InternshipOffer offer
            where offer.offerId in :ids
            order by offer.offerId
            """)
    List<InternshipOffer> findAllForUpdate(
            @Param("ids") List<Long> offerIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<InternshipOffer> findByCompany_CompanyIdOrderByOfferId(
            Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select offer from InternshipOffer offer
            where offer.assignedRecruiter.userId = :id
               or offer.originalAuthor.userId = :id
            order by offer.offerId
            """)
    List<InternshipOffer> findRecruiterReferencesForUpdate(
            @Param("id") UUID recruiterId);

    @Query("""
            select offer from InternshipOffer offer
            join fetch offer.company
            where offer.status =
                Internship.Management.System.offer.OfferStatus.OPEN
            order by offer.offerId desc
            """)
    List<InternshipOffer> findOpenOffers();

    @EntityGraph(attributePaths = "company")
    Slice<InternshipOffer> findByStatusAndCompanyIsNotNull(OfferStatus status, Pageable page);

    @Query("""
            select offer from InternshipOffer offer
            join offer.company company
            where offer.status =
                Internship.Management.System.offer.OfferStatus.OPEN
              and (cast(:keywordPattern as String) is null
                   or lower(offer.title) like lower(cast(:keywordPattern as String)) escape '!'
                   or lower(offer.description) like lower(cast(:keywordPattern as String)) escape '!'
                   or lower(offer.requirements) like lower(cast(:keywordPattern as String)) escape '!')
              and (cast(:internshipType as String) is null
                   or offer.internshipType = :internshipType)
              and (cast(:location as String) is null
                   or lower(trim(offer.location)) = lower(cast(:location as String)))
            """)
    List<InternshipOffer> findMatchingOpenOffers(
            @Param("keywordPattern") String keywordPattern,
            @Param("internshipType") InternshipType internshipType,
            @Param("location") String location);
}
