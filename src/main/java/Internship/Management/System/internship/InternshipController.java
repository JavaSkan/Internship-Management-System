package Internship.Management.System.internship;

import Internship.Management.System.application.ApplicationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/internships")
public class InternshipController {
    private final InternshipControl control;

    public InternshipController(InternshipControl control) {
        this.control = control;
    }

    @GetMapping
    public InternshipView.Page list(Principal principal, @RequestParam(defaultValue = "false") boolean eligibleOnly) {
        return control.getInternships(control.authenticatedAccount(principal), eligibleOnly);
    }

    @GetMapping("/{id}")
    public InternshipView.Details details(Principal principal, @PathVariable long id) {
        return control.getInternshipDetails(control.authenticatedAccount(principal), id);
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/cancel")
    public void cancel(Principal principal, @PathVariable long id, @RequestBody CancellationForm form) {
        control.cancelInternship(control.authenticatedAccount(principal), id, form.reason());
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
                "The internship changed while this request was in progress. Refresh and try again.")).build();
    }

    public record CancellationForm(String reason) { }
}
