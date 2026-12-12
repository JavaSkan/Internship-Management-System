package Internship.Management.System.account;

import Internship.Management.System.account.access.AccountPrincipal;
import Internship.Management.System.application.ApplicationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    public record Confirmation(boolean confirmed) { }
    public record DeletionResult(AccountControl.DeletionStatus status) { }

    private final AccountControl accounts;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public AccountController(AccountControl accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/me/deletion-eligibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkOwnDeletion(Principal principal) {
        accounts.checkDeletionEligibility(principal, null);
    }

    @GetMapping("/{accountId}/deletion-eligibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkDeletion(@PathVariable UUID accountId, Principal principal) {
        accounts.checkDeletionEligibility(principal, accountId);
    }

    @PostMapping("/me/delete")
    public ResponseEntity<DeletionResult> deleteOwnAccount(@RequestBody Confirmation confirmation,
            Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        return delete(null, confirmation, authentication, request, response);
    }

    @PostMapping("/{accountId}/delete")
    public ResponseEntity<DeletionResult> deleteAccount(@PathVariable UUID accountId, @RequestBody Confirmation confirmation,
            Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        return delete(accountId, confirmation, authentication, request, response);
    }

    private ResponseEntity<DeletionResult> delete(UUID accountId, Confirmation confirmation, Authentication authentication,
            HttpServletRequest request, HttpServletResponse response) {
        if (confirmation == null || !confirmation.confirmed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirm that you want to delete this account.");
        }
        AccountControl.DeletionStatus status = accounts.requestDeletion(authentication, accountId);
        if (authentication.getPrincipal() instanceof AccountPrincipal caller
                && (accountId == null || accountId.equals(caller.getUserId()))) {
            logout.logout(request, response, authentication);
        }
        return ResponseEntity.status(status == AccountControl.DeletionStatus.PENDING ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(new DeletionResult(status));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> accountError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getBody());
    }

    @ExceptionHandler(ApplicationException.class)
    ResponseEntity<ProblemDetail> workflowError(ApplicationException exception) {
        HttpStatus status = switch (exception.kind()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, exception.getMessage()));
    }
}
