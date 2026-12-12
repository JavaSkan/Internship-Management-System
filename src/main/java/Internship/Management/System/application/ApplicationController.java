package Internship.Management.System.application;

import Internship.Management.System.application.submission.SubmissionRequest;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import org.springframework.core.io.Resource;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {
    private final ApplicationControl control;

    public ApplicationController(ApplicationControl control) {
        this.control = control;
    }

    @GetMapping
    public ApplicationView.Page list(Principal principal, @RequestParam(defaultValue = "false") boolean acceptedOnly) {
        return control.getApplications(control.authenticatedAccount(principal), acceptedOnly);
    }

    @GetMapping("/form")
    public ApplicationView.Form form(Principal principal, @RequestParam long offerId) {
        return control.getApplicationForm(control.authenticatedAccount(principal), offerId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Long>> submit(Principal principal, @ModelAttribute SubmissionForm form) {
        var account = control.authenticatedAccount(principal);
        if (form.offerId() == null || form.offerId() <= 0) {
            throw new ApplicationException(ApplicationException.Kind.INVALID, "Select an internship offer.");
        }
        var additional = new ArrayList<FileSelection>();
        if (form.documentIds() != null) {
            for (Long id : form.documentIds()) additional.add(selection(id, null));
        }
        if (form.supportingFiles() != null) {
            for (MultipartFile file : form.supportingFiles()) {
                FileSelection selection = selection(null, file);
                if (selection.upload() != null) additional.add(selection);
            }
        }
        long id = control.submitApplication(new SubmissionRequest(account, form.offerId(),
                selection(form.cvId(), form.cvFile()), selection(form.coverLetterId(), form.coverLetterFile()),
                additional, form.motivation()));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    @GetMapping("/{id}")
    public ApplicationView.Details details(Principal principal, @PathVariable long id) {
        return control.getApplicationDetails(control.authenticatedAccount(principal), id);
    }

    @GetMapping("/{id}/documents/{documentId}")
    public ResponseEntity<Resource> document(Principal principal, @PathVariable long id, @PathVariable long documentId) {
        var pdf = control.readSubmittedDocument(control.authenticatedAccount(principal), id, documentId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(pdf.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(pdf.content());
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/decision")
    public void decide(Principal principal, @PathVariable long id, @RequestBody DecisionForm form) {
        control.submitDecision(control.authenticatedAccount(principal), id, form.decision(), form.reason());
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/confirm")
    public void confirm(Principal principal, @PathVariable long id) {
        control.confirmApplication(control.authenticatedAccount(principal), id);
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/withdraw")
    public void withdraw(Principal principal, @PathVariable long id) {
        control.withdrawApplication(control.authenticatedAccount(principal), id);
    }

    @ExceptionHandler(ApplicationException.class)
    ResponseEntity<ProblemDetail> error(ApplicationException exception) {
        HttpStatus status = switch (exception.kind()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.of(ProblemDetail.forStatusAndDetail(status, exception.getMessage())).build();
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<ProblemDetail> concurrentChange() {
        return ResponseEntity.of(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The application changed while this request was in progress. Refresh and try again.")).build();
    }

    private static FileSelection selection(Long id, MultipartFile file) {
        if (file != null && file.isEmpty() && (file.getOriginalFilename() == null || file.getOriginalFilename().isEmpty())) file = null;
        return new FileSelection(id, file);
    }

    public record SubmissionForm(Long offerId, Long cvId, MultipartFile cvFile, Long coverLetterId, MultipartFile coverLetterFile,
                                 List<Long> documentIds, List<MultipartFile> supportingFiles, String motivation) { }
    public record DecisionForm(ApplicationControl.Decision decision, String reason) { }
}
