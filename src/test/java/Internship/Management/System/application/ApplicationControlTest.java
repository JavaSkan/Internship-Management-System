package Internship.Management.System.application;

import Internship.Management.System.application.ApplicationPorts.*;
import Internship.Management.System.application.submission.SubmissionRequest;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import Internship.Management.System.document.DocumentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static Internship.Management.System.account.UserType.*;
import static Internship.Management.System.application.ApplicationControl.Decision.*;
import static Internship.Management.System.application.ApplicationException.Kind.*;
import static Internship.Management.System.application.ApplicationStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApplicationControlTest {
    private static final long ID = 10;
    private static final long UNIVERSITY = 20;
    private static final long OFFER = 30;
    private static final LocalDate START = LocalDate.of(2027, 6, 1);
    private static final LocalDate END = START.plusMonths(2);

    private final Account student = new Account(UUID.randomUUID(), STUDENT, true, UNIVERSITY, "Student");
    private final Account recruiter = new Account(UUID.randomUUID(), COMPANY_RECRUITER, true, null, "Recruiter");
    private final Account university = new Account(UUID.randomUUID(), UNIVERSITY_ADMIN, true, UNIVERSITY, "University admin");
    private final ApplicationRepository repository = mock(ApplicationRepository.class);
    private final Accounts accounts = mock(Accounts.class);
    private final Offers offers = mock(Offers.class);
    private final Documents documents = mock(Documents.class);
    private final Internships internships = mock(Internships.class);
    private final Notifications notifications = mock(Notifications.class);
    private final ApplicationControl control = new ApplicationControl(repository, Optional.of(accounts), Optional.of(offers),
            Optional.of(documents), Optional.of(internships), Optional.of(notifications));

    @BeforeEach
    void identities() {
        for (Account account : List.of(student, recruiter, university)) {
            when(accounts.find(account.id())).thenReturn(Optional.of(account));
        }
        when(accounts.universityAdministrator(UNIVERSITY)).thenReturn(Optional.of(university.id()));
        when(accounts.lockUniversityAdministrator(UNIVERSITY, university.id())).thenReturn(true);
        when(repository.lockStudent(student.id())).thenReturn(Optional.of(student.id()));
        when(offers.findForUpdate(OFFER)).thenReturn(Optional.of(new Offer(OFFER, true, recruiter.id(),
                "Internship", "Company", START, END)));
    }

    @Test
    void submissionStoresPrivateFilesAfterAllChecksAndSnapshotsUniversity() {
        var cvUpload = new MockMultipartFile("cvFile", "cv.pdf", "application/pdf", "%PDF-example".getBytes());
        when(documents.validUpload(cvUpload)).thenReturn(true);
        when(documents.findForSubmission(2)).thenReturn(Optional.of(document(2, DocumentType.COVER_LETTER)));
        when(documents.storeForApplication(ID, student.id(), DocumentType.CV, cvUpload)).thenReturn(1L);
        when(repository.saveAndFlush(any())).thenAnswer(call -> withId(call.getArgument(0)));
        var request = new SubmissionRequest(student, OFFER, new FileSelection(null, cvUpload), new FileSelection(2L, null),
                List.of(), " Motivation ");

        assertEquals(ID, control.submitApplication(request));

        var order = inOrder(documents, repository);
        order.verify(documents).validUpload(cvUpload);
        order.verify(documents).findForSubmission(2);
        var stored = org.mockito.ArgumentCaptor.forClass(Application.class);
        order.verify(repository).saveAndFlush(stored.capture());
        order.verify(documents).storeForApplication(ID, student.id(), DocumentType.CV, cvUpload);
        assertEquals(PENDING, stored.getValue().getStatus());
        assertEquals(UNIVERSITY, stored.getValue().getUniversityAtSubmissionId());
        assertEquals("Motivation", stored.getValue().getMotivation());
        assertEquals(2, stored.getValue().getSubmittedDocuments().size());
    }

    @Test
    void anUnwithdrawnApplicationStopsSubmissionBeforeDocumentValidation() {
        when(repository.existsByStudentIdAndOfferIdAndStatusNot(student.id(), OFFER, WITHDRAWN)).thenReturn(true);
        var request = new SubmissionRequest(student, OFFER, null, null, List.of(), null);

        assertEquals(CONFLICT, assertThrows(ApplicationException.class, () -> control.submitApplication(request)).kind());

        verifyNoInteractions(documents);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void onlyAssignedRecruiterMayDecideAndRejectionReasonIsOptional() {
        Application application = existing();
        Account other = new Account(UUID.randomUUID(), COMPANY_RECRUITER, true, null, "Other recruiter");
        when(accounts.find(other.id())).thenReturn(Optional.of(other));
        assertEquals(FORBIDDEN, assertThrows(ApplicationException.class,
                () -> control.submitDecision(other, ID, ACCEPT, null)).kind());
        assertEquals(PENDING, application.getStatus());

        control.submitDecision(recruiter, ID, REJECT, null);
        assertEquals(REJECTED, application.getStatus());
        verify(notifications).notifyUser(student.id(), Event.REJECTED, ID, null);
        assertEquals(CONFLICT, assertThrows(ApplicationException.class,
                () -> control.submitDecision(recruiter, ID, ACCEPT, null)).kind());
    }

    @Test
    void confirmationRefusesOverlapAndWithdrawalNotifiesTheOriginalAccepter() {
        var application = existing();
        control.submitDecision(recruiter, ID, ACCEPT, null);
        when(internships.overlapsNonCancelled(student.id(), START, END)).thenReturn(true, false);
        assertEquals(CONFLICT, assertThrows(ApplicationException.class, () -> control.confirmApplication(student, ID)).kind());
        assertEquals(ACCEPTED, application.getStatus());

        control.confirmApplication(student, ID);
        assertEquals(STUDENT_CONFIRMED, application.getStatus());
        assertEquals(START, application.getReservedStartDate());
        verify(notifications).notifyUser(recruiter.id(), Event.STUDENT_CONFIRMED, ID, null);
        verify(notifications).notifyUser(university.id(), Event.STUDENT_CONFIRMED, ID, null);

        control.withdrawApplication(student, ID);
        assertEquals(WITHDRAWN, application.getStatus());
        assertNull(application.getReservedStartDate());
        verify(notifications).notifyUser(recruiter.id(), Event.APPLICATION_WITHDRAWN, ID, null);
        verify(notifications, never()).notifyUser(university.id(), Event.APPLICATION_WITHDRAWN, ID, null);
    }

    @Test
    void pendingWithdrawalDoesNotNotifyAnyone() {
        var application = existing();
        control.withdrawApplication(student, ID);
        assertEquals(WITHDRAWN, application.getStatus());
        verifyNoInteractions(notifications);
    }

    @Test
    void approvalUsesReservedDatesAndStaleDecisionsCannotCreateAnotherInternship() {
        var application = existing();
        control.submitDecision(recruiter, ID, ACCEPT, null);
        control.confirmApplication(student, ID);
        when(offers.findForUpdate(OFFER)).thenReturn(Optional.of(new Offer(OFFER, true, recruiter.id(),
                "Internship", "Company", START.plusDays(7), END.plusDays(7))));
        control.submitDecision(university, ID, APPROVE, null);

        assertEquals(APPROVED, application.getStatus());
        assertNull(application.getReservedStartDate());
        assertThrows(ApplicationException.class, () -> control.submitDecision(university, ID, APPROVE, null));
        verify(internships).createFromApproval(new ApprovedApplication(ID, OFFER, student.id(), UNIVERSITY, START, END));
        verify(notifications).notifyUser(student.id(), Event.APPROVED, ID, null);
        verify(notifications).notifyUser(recruiter.id(), Event.APPROVED, ID, null);
    }

    @Test
    void universityRequiresCurrentIncumbentAndRejectionReason() {
        var application = existing();
        control.submitDecision(recruiter, ID, ACCEPT, null);
        control.confirmApplication(student, ID);
        when(accounts.lockUniversityAdministrator(UNIVERSITY, university.id())).thenReturn(false);
        assertEquals(FORBIDDEN, assertThrows(ApplicationException.class, () -> control.submitDecision(university, ID, APPROVE, null)).kind());
        when(accounts.lockUniversityAdministrator(UNIVERSITY, university.id())).thenReturn(true);
        assertEquals(INVALID, assertThrows(ApplicationException.class, () -> control.submitDecision(university, ID, REJECT, " ")).kind());

        control.submitDecision(university, ID, REJECT, "University reason");
        assertEquals(UNIVERSITY_REJECTED, application.getStatus());
        assertNull(application.getReservedStartDate());
        verify(internships, never()).createFromApproval(any());
        verify(notifications).notifyUser(student.id(), Event.UNIVERSITY_REJECTED, ID, "University reason");
    }

    @Test
    void formerRecruiterAndUnattachedDocumentAreDeniedBeforeFileStorageIsRead() {
        var application = existing();
        application.attachSubmittedDocuments(java.util.Map.of(1L, DocumentType.CV, 2L, DocumentType.COVER_LETTER));
        when(repository.findById(ID)).thenReturn(Optional.of(application));
        when(offers.find(OFFER)).thenReturn(Optional.of(new Offer(OFFER, true, UUID.randomUUID(), "Internship", "Company", START, END)));
        assertEquals(FORBIDDEN, assertThrows(ApplicationException.class, () -> control.readSubmittedDocument(recruiter, ID, 1)).kind());
        assertEquals(NOT_FOUND, assertThrows(ApplicationException.class, () -> control.readSubmittedDocument(student, ID, 3)).kind());
        verifyNoInteractions(documents);
    }

    private Document document(long id, DocumentType type) {
        return new Document(id, student.id(), type, "saved.pdf", true, true, 100);
    }

    private Application existing() {
        Application application = withId(Application.submit(student.id(), OFFER, UNIVERSITY, null, LocalDateTime.now()));
        ApplicationRepository.TransitionKey key = mock(ApplicationRepository.TransitionKey.class);
        when(key.getStudentId()).thenReturn(student.id());
        when(key.getOfferId()).thenReturn(OFFER);
        when(repository.findTransitionKey(ID)).thenReturn(Optional.of(key));
        when(repository.findForUpdate(ID)).thenReturn(Optional.of(application));
        return application;
    }

    private static Application withId(Application application) {
        ReflectionTestUtils.setField(application, "applicationId", ID);
        return application;
    }
}
