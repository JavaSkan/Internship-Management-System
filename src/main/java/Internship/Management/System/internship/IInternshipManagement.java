package Internship.Management.System.internship;

import Internship.Management.System.application.ApplicationPorts;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Internal workflow contract. The account and organization owners authorize and coordinate cleanup. */
public interface IInternshipManagement extends ApplicationPorts.Internships {
    record Cancellation(long internshipId, long applicationId, long offerId, Long universityId) { }

    boolean hasOngoingInternshipForStudent(UUID studentId);
    boolean hasOngoingInternshipsForUniversity(long universityId);
    boolean hasOngoingInternshipsForOffers(Collection<Long> offerIds);

    /** Rejects ongoing placements before changing records. Call before erasing application identities. */
    List<Cancellation> cancelFutureInternshipsForAccountDeletion(UUID studentId);

    /** Call with the university closure lock held and before detaching application university IDs. */
    List<Cancellation> cancelFutureInternshipsForUniversityClosure(long universityId);

    /** Call with the closing company's offer locks held and before archiving its offers. */
    List<Cancellation> cancelFutureInternshipsForCompanyClosure(Collection<Long> offerIds);
}
