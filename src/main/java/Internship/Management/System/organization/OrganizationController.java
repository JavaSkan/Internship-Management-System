package Internship.Management.System.organization;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.User;
import Internship.Management.System.account.access.LoginControl;
import Internship.Management.System.account.access.AccessLevel;
import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.organization.succession.AdministrationTransferControl;
import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;

import java.security.Principal;

@RestController
@RequestMapping("/organizations")
public class OrganizationController {

    private final OrganizationControl organizationControl;
    private final AccountRegistry accountRegistry;
    private final LoginControl loginControl;
    private final InstitutionalVerificationControl verification;
    private final AdministrationTransferControl transfer;

    public OrganizationController(
            OrganizationControl organizationControl,
            AccountRegistry accountRegistry,
            LoginControl loginControl,
            InstitutionalVerificationControl verification,
            AdministrationTransferControl transfer) {
        this.organizationControl = organizationControl;
        this.accountRegistry = accountRegistry;
        this.loginControl = loginControl;
        this.verification = verification;
        this.transfer = transfer;
    }

    public record BrowserOrganization(String name, String type, String description, String address, String email,
                                      String phoneNumber, String website, String industry) { }
    public record Review(AccountStatus decision) { }
    public record Transfer(AdministrationTransferControl.Action action) { }
    public record Transferred(boolean transferred) { }
    public record Closure(boolean closed) { }

    @GetMapping("/data")
    public java.util.Map<String, BrowserOrganization> organization(Principal principal) {
        if (loginControl.accessFor(principal) == AccessLevel.ORGANIZATION_CREATION) return java.util.Map.of();
        Administrator administrator = requireAdministrator(principal, AccessLevel.ADMINISTRATION);
        return java.util.Map.of("organization", browserOrganization(
                organizationControl.loadOwnPage(administrator, AccessLevel.ADMINISTRATION)));
    }

    @PostMapping(value = "/create", consumes = "application/json")
    public BrowserOrganization create(@RequestBody OrganizationPageData data, Principal principal) {
        return browserOrganization(organizationControl.createOrganization(
                requireAdministrator(principal, AccessLevel.ORGANIZATION_CREATION), data, AccessLevel.ORGANIZATION_CREATION));
    }

    @PostMapping(value = "/edit", consumes = "application/json")
    public BrowserOrganization edit(@RequestBody OrganizationPageData data, Principal principal) {
        Administrator administrator = requireAdministrator(principal, AccessLevel.ADMINISTRATION);
        OrganizationPageData current = organizationControl.loadOwnPage(administrator, AccessLevel.ADMINISTRATION).getPageData();
        OrganizationPageData changes = new OrganizationPageData(data.name(), data.description(),
                presentOrCurrent(data.address(), current.address()), presentOrCurrent(data.email(), current.email()),
                presentOrCurrent(data.phoneNumber(), current.phoneNumber()), presentOrCurrent(data.website(), current.website()),
                presentOrCurrent(data.industry(), current.industry()));
        return browserOrganization(organizationControl.editOrganizationPage(administrator, changes, AccessLevel.ADMINISTRATION));
    }

    @PostMapping(value = "/delete", consumes = "application/json")
    public Closure close(@RequestBody Internship.Management.System.account.AccountController.Confirmation confirmation,
                         Principal principal, HttpServletRequest request) {
        if (!confirmation.confirmed()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirm organization closure.");
        boolean closed = organizationControl.deleteOrganization(requireAdministrator(principal, AccessLevel.ADMINISTRATION),
                AccessLevel.ADMINISTRATION);
        if (closed && request.getSession(false) != null) request.getSession(false).invalidate();
        return new Closure(closed);
    }

    @GetMapping("/member-requests")
    public List<InstitutionalVerificationControl.PendingMember> memberRequests(Principal principal) {
        return verification.getPendingRequests(principal);
    }

    @GetMapping("/members")
    public List<InstitutionalVerificationControl.Member> members(Principal principal) {
        return verification.getMembers(principal);
    }

    @PostMapping("/member-requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decideMember(@PathVariable UUID id, @RequestBody Review review, Principal principal) {
        verification.submitDecision(principal, id, review.decision());
    }

    @GetMapping("/successors")
    public List<AdministrationTransferControl.Successor> successors(Principal principal) {
        return transfer.getEligibleSuccessors(principal);
    }

    @PostMapping("/successors/{id}")
    public Transferred decideSuccessor(@PathVariable UUID id, @RequestBody Transfer selection, Principal principal,
                                       HttpServletRequest request) {
        boolean transferred = transfer.submitAction(principal, id, selection.action());
        if (transferred && request.getSession(false) != null) request.getSession(false).invalidate();
        return new Transferred(transferred);
    }

    private static BrowserOrganization browserOrganization(Organization organization) {
        OrganizationPageData data = organization.getPageData();
        return new BrowserOrganization(data.name(), organization instanceof Company ? "Company" : "University", data.description(),
                data.address(), data.email(), data.phoneNumber(), data.website(), data.industry());
    }

    private static String presentOrCurrent(String submitted, String current) {
        return submitted == null ? current : submitted.isBlank() ? null : submitted.strip();
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> organizationError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(error.getBody());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalidOrganization(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage()));
    }

    private Administrator requireAdministrator(
            Principal principal, AccessLevel requiredAccess) {

        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        User user = accountRegistry.requireUser(principal);

        if (!(user instanceof Administrator administrator)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        AccessLevel access =
                loginControl.accessFor(principal);

        if (access != requiredAccess) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        return administrator;
    }

    @GetMapping("/create")
    ResponseEntity<Void> creationPage() {
        return redirect("/organizations/form.html");
    }

    @GetMapping("/own")
    ResponseEntity<Void> ownPage() {
        return redirect("/organizations/details.html");
    }

    @GetMapping("/edit")
    ResponseEntity<Void> editingPage() {
        return redirect("/organizations/form.html?mode=edit");
    }

    private static ResponseEntity<Void> redirect(String path) {
        return ResponseEntity.status(HttpStatus.FOUND).location(java.net.URI.create(path)).build();
    }
}
