package Internship.Management.System.application.submission;

import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationPorts.Account;
import Internship.Management.System.application.ApplicationPorts.Document;
import Internship.Management.System.application.ApplicationPorts.Documents;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import Internship.Management.System.document.DocumentType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static Internship.Management.System.account.UserType.STUDENT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubmissionCheckTest {
    private final Account student = new Account(UUID.randomUUID(), STUDENT, true, 1L, "Student");
    private final Documents documents = mock(Documents.class);
    private final SubmissionCheck files = new SubmissionFilesCheck(() -> documents);

    @Test
    void inactiveStudentAndClosedOfferStopTheChainBeforeLookingAtFilesOrPastApplications() {
        var inactive = new Account(student.id(), STUDENT, false, 1L, "Student");
        var checks = new ActiveStudentCheck(new OpenOfferCheck(id -> false,
                new PriorApplicationCheck((id, offer) -> { fail("Past applications should not be checked."); return true; }, files)));
        assertEquals(ApplicationException.Kind.FORBIDDEN, assertThrows(ApplicationException.class,
                () -> checks.validate(new SubmissionRequest(inactive, 1, null, null, List.of(), null))).kind());
        assertEquals(ApplicationException.Kind.CONFLICT, assertThrows(ApplicationException.class,
                () -> checks.validate(new SubmissionRequest(student, 1, null, null, List.of(), null))).kind());
        verifyNoInteractions(documents);
    }

    @Test
    void aCoverLetterIsRequiredAndAnOwnedCvCannotBeReusedAsAnotherAttachment() {
        when(documents.findForSubmission(1)).thenReturn(Optional.of(saved(1, student.id(), DocumentType.CV)));
        when(documents.findForSubmission(2)).thenReturn(Optional.of(saved(2, student.id(), DocumentType.COVER_LETTER)));
        var cv = new FileSelection(1L, null);
        var cover = new FileSelection(2L, null);
        assertThrows(ApplicationException.class, () -> files.validate(request(cv, null, List.of())));
        assertThrows(ApplicationException.class, () -> files.validate(request(cv, cover, List.of(cv))));
        assertDoesNotThrow(() -> files.validate(request(cv, cover, List.of())));
    }

    @Test
    void rejectsAnothersSavedDocumentAndRejectsOversizedOrInvalidUploads() {
        when(documents.findForSubmission(1)).thenReturn(Optional.of(saved(1, UUID.randomUUID(), DocumentType.CV)));
        assertThrows(ApplicationException.class, () -> files.validate(request(new FileSelection(1L, null), null, List.of())));
        var oversized = new MockMultipartFile("cvFile", "cv.pdf", "application/pdf", new byte[5 * 1024 * 1024 + 1]);
        assertThrows(ApplicationException.class, () -> files.validate(request(new FileSelection(null, oversized), null, List.of())));
        verify(documents, never()).validUpload(oversized);
        var invalid = new MockMultipartFile("cvFile", "cv.pdf", "application/pdf", "not pdf".getBytes());
        assertThrows(ApplicationException.class, () -> files.validate(request(new FileSelection(null, invalid), null, List.of())));
        verify(documents).validUpload(invalid);
    }

    private SubmissionRequest request(FileSelection cv, FileSelection cover, List<FileSelection> other) {
        return new SubmissionRequest(student, 1, cv, cover, other, null);
    }

    private static Document saved(long id, UUID studentId, DocumentType type) {
        return new Document(id, studentId, type, "saved.pdf", true, true, 100);
    }
}
