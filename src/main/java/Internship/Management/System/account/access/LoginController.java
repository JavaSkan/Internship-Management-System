package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import java.net.URI;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class LoginController {
    private final AccountRegistry accounts;
    private final LoginControl login;

    public LoginController(AccountRegistry accounts, LoginControl login) {
        this.accounts = accounts;
        this.login = login;
    }

    @GetMapping({"/accounts/login", "/login"})
    public ResponseEntity<Void> loginPage() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/accounts/login.html")).build();
    }

    @GetMapping("/api/auth/me")
    @Transactional(readOnly = true)
    public Session getSession(Principal principal) {
        var user = accounts.requireUser(principal);
        var context = user.getAccountContext();
        var organization = context.organization();
        Long organizationId = switch (organization) {
            case Company company -> company.getCompanyId();
            case University university -> university.getUniversityId();
            case null, default -> null;
        };
        return new Session(user.getUserId(), user.getFirstName() + " " + user.getLastName(), user.getUserType(),
                user.getAccountStatus(), user.getEmailVerified(), login.determineAccessLevel(context), organizationId,
                organizationId == null ? null : organization.getName());
    }

    @GetMapping("/api/auth/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf(CsrfToken token) {
        token.getToken();
    }
}
