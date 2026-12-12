package Internship.Management.System.application;

import java.util.UUID;

/** Internal queries and changes used by the owning offer, document, account and organization workflows. */
public interface IApplicationManagement {
    boolean referencesOffer(long offerId);
    boolean hasReservedDates(long offerId);
    boolean referencesDocument(long documentId);
    void cancelUnresolvedForArchivedOffer(long offerId);
    void prepareStudentErasure(UUID studentId);
    void detachErasedRecruiter(UUID recruiterId);
    void detachClosedUniversity(long universityId);
}
