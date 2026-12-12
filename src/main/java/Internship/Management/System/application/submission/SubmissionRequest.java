package Internship.Management.System.application.submission;

import Internship.Management.System.application.ApplicationPorts.Account;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record SubmissionRequest(Account student, long offerId, FileSelection cv, FileSelection coverLetter,
                                List<FileSelection> additionalFiles, String motivation) {
    public SubmissionRequest {
        additionalFiles = additionalFiles == null ? List.of() : List.copyOf(additionalFiles);
    }

    public record FileSelection(Long documentId, MultipartFile upload) { }

    /** Includes the required slots, even when one is missing, so the last check can report it. */
    public List<FileSelection> documents() {
        List<FileSelection> files = new ArrayList<>();
        files.add(cv);
        files.add(coverLetter);
        files.addAll(additionalFiles);
        return Collections.unmodifiableList(files);
    }
}
