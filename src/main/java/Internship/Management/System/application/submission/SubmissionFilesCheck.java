package Internship.Management.System.application.submission;

import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationPorts.Documents;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import Internship.Management.System.document.DocumentType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public final class SubmissionFilesCheck extends SubmissionCheck {
    public static final long MAX_PDF_BYTES = 5L * 1024 * 1024;
    private final Supplier<Documents> documents;

    public SubmissionFilesCheck(Supplier<Documents> documents) {
        super(null);
        this.documents = documents;
    }

    @Override
    protected void check(SubmissionRequest request) {
        Set<Long> selected = new HashSet<>();
        validate(request.student().id(), request.cv(), DocumentType.CV, selected);
        validate(request.student().id(), request.coverLetter(), DocumentType.COVER_LETTER, selected);
        for (FileSelection file : request.additionalFiles()) {
            validate(request.student().id(), file, DocumentType.SUPPORTING_DOCUMENT, selected);
        }
    }

    private void validate(UUID owner, FileSelection file, DocumentType type, Set<Long> selected) {
        if (file == null || (file.documentId() == null) == (file.upload() == null)) {
            throw invalid("Choose one saved file or one new PDF for each document slot.");
        }
        if (file.upload() != null) {
            if (file.upload().isEmpty() || file.upload().getSize() > MAX_PDF_BYTES || !documents.get().validUpload(file.upload())) {
                throw invalid("Upload a valid PDF of at most 5 MB.");
            }
        } else {
            if (!selected.add(file.documentId())) throw invalid("The same document cannot be selected twice.");
            boolean valid = documents.get().findForSubmission(file.documentId()).filter(document ->
                    owner.equals(document.ownerId()) && document.profileFile() && document.type() == type
                            && document.pdf() && document.size() > 0 && document.size() <= MAX_PDF_BYTES).isPresent();
            if (!valid) throw invalid("Choose an owned, eligible PDF of the correct document type.");
        }
    }

    private static ApplicationException invalid(String message) {
        return new ApplicationException(ApplicationException.Kind.INVALID, message);
    }
}
