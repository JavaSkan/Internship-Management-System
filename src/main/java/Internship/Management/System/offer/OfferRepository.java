package Internship.Management.System.offer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OfferRepository extends JpaRepository<InternshipOffer, Long> {
    List<InternshipOffer> findByStatus(OfferStatus status);

    List<InternshipOffer> findByAssignedRecruiter_UserId(UUID recruiterId);

    List<InternshipOffer> findByCompany_CompanyId(Long companyId);

    @Query("""
            select offer from InternshipOffer offer
            join offer.company company
            where offer.status = Internship.Management.System.offer.OfferStatus.OPEN
            """)
    List<InternshipOffer> findOpenOffers();
}
