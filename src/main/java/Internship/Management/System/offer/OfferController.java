package Internship.Management.System.offer;

import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.UserType;
import Internship.Management.System.organization.CompanyRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
public class OfferController {

    private final IOfferManagement offerControl;
    private final CompanyRepository companies;
    private final AccountRegistry accounts;

    public OfferController(IOfferManagement offerControl, CompanyRepository companies, AccountRegistry accounts) {
        this.offerControl = offerControl;
        this.companies = companies;
        this.accounts = accounts;
    }

    public record BrowserOffer(Long id, Long companyId, String companyName, String title,
                               String location, String status, String description, String requirements, InternshipType internshipType,
                               LocalDate startDate, LocalDate endDate, boolean canApply, boolean canFollow, boolean canManage) { }
    public record Confirmation(boolean confirmed) { }
    public record Reassignment(List<Long> offerIds, UUID targetRecruiterId) { }

    @GetMapping("/api/offers/{id}")
    public BrowserOffer offer(@PathVariable long id, Principal principal) {
        var account = principal == null ? null : accounts.authenticatedAccount(principal.getName()).orElse(null);
        if (account == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to view this offer.");
        var matching = switch (account.type()) {
            case COMPANY_ADMIN -> offerControl.getReassignmentOptions(principal).offers().stream()
                    .filter(offer -> offer.offerId() == id).findFirst();
            case COMPANY_RECRUITER -> offerControl.getAssignedOffers(principal).stream()
                    .filter(offer -> offer.offerId() == id).findFirst()
                    .or(() -> offerControl.getOpenOfferDetails(principal, id));
            default -> offerControl.getOpenOfferDetails(principal, id);
        };
        OfferView offer = matching.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found."));
        boolean student = account.type() == UserType.STUDENT;
        boolean assigned = account.type() == UserType.COMPANY_RECRUITER && account.id().equals(offer.assignedRecruiterId());
        return browserOffer(offer, student && account.active(), student, assigned);
    }

    @GetMapping(value = "/api/offers", params = "!page")
    public List<BrowserOffer> offers(@RequestParam(required = false) String q, @RequestParam(required = false) String location,
                                     @RequestParam(required = false) InternshipType mode, Principal principal) {
        var account = principal == null ? null : accounts.authenticatedAccount(principal.getName()).orElse(null);
        if (account == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to browse offers.");
        List<OfferView> matching = switch (account.type()) {
            case COMPANY_RECRUITER -> offerControl.getAssignedOffers(principal);
            case COMPANY_ADMIN -> offerControl.getReassignmentOptions(principal).offers();
            default -> offerControl.searchOpenOffers(principal, q, new OfferFilters(mode, location));
        };
        boolean student = account.type() == UserType.STUDENT;
        return matching.stream().map(offer -> browserOffer(offer, student && account.active(), student, account.type() == UserType.COMPANY_RECRUITER)).toList();
    }

    @GetMapping(value = "/api/offers", params = "page")
    public OfferBrowsePage offerPage(@RequestParam int page, @RequestParam(required = false) String q,
                                    @RequestParam(required = false) String location,
                                    @RequestParam(required = false) InternshipType mode, Principal principal) {
        return offerControl.browseOffers(principal, q, new OfferFilters(mode, location), page);
    }

    @PostMapping("/api/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public BrowserOffer publish(@RequestBody OfferDetails details, Principal principal) {
        return browserOffer(offerControl.publishOffer(principal, details), false, false, true);
    }

    private BrowserOffer browserOffer(OfferView offer, boolean canApply, boolean canFollow, boolean canManage) {
        String name = offer.companyId() == null ? null : companies.findById(offer.companyId()).map(company -> company.getName()).orElse(null);
        return new BrowserOffer(offer.offerId(), offer.companyId(), name, offer.title(), offer.location(),
                offer.status().name(), offer.description(), offer.requirements(), offer.internshipType(),
                offer.startDate(), offer.endDate(), canApply && offer.isAvailable(), canFollow && offer.isAvailable(),
                canManage && offer.status() != OfferStatus.ARCHIVED);
    }

    @GetMapping("/api/offers/{id}/management")
    public OfferManagementDetails management(@PathVariable long id, Principal principal) {
        return offerControl.getManagementDetails(principal, id);
    }

    @PostMapping("/api/offers/{id}/edit")
    public OfferView edit(@PathVariable long id, @RequestBody OfferDetails details, Principal principal) {
        return offerControl.editOffer(principal, id, details);
    }

    @PostMapping("/api/offers/{id}/close")
    public OfferView close(@PathVariable long id, Principal principal) {
        return offerControl.closeOffer(principal, id);
    }

    @PostMapping("/api/offers/{id}/reopen")
    public OfferView reopen(@PathVariable long id, Principal principal) {
        return offerControl.reopenOffer(principal, id);
    }

    @PostMapping("/api/offers/{id}/delete")
    public IOfferManagement.Removal delete(@PathVariable long id, @RequestBody Confirmation confirmation,
                                           Principal principal) {
        return offerControl.deleteOffer(principal, id, confirmation.confirmed());
    }

    @GetMapping("/api/offers/reassign")
    public OfferReassignmentOptions reassignmentOptions(Principal principal) {
        return offerControl.getReassignmentOptions(principal);
    }

    @PostMapping("/api/offers/reassign")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reassign(@RequestBody Reassignment selection, Principal principal) {
        offerControl.reassignOffers(principal, selection.offerIds(), selection.targetRecruiterId());
    }

    @GetMapping({"/offers", "/offers/assigned", "/offers/reassign"})
    public ResponseEntity<Void> offerListPage() {
        return redirect("/offers/list.html");
    }

    @GetMapping("/offers/{id:[0-9]+}")
    public ResponseEntity<Void> offerPage(@PathVariable long id) {
        return redirect("/offers/details.html?id=" + id);
    }

    @GetMapping("/offers/publish")
    public ResponseEntity<Void> publicationPage() {
        return redirect("/offers/form.html");
    }

    @GetMapping("/offers/{id}/edit")
    public ResponseEntity<Void> offerEditPage(@PathVariable long id) {
        return redirect("/offers/form.html?id=" + id);
    }

    private static ResponseEntity<Void> redirect(String path) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(path)).build();
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, SecurityException.class,
            ResponseStatusException.class})
    ResponseEntity<ProblemDetail> offerError(RuntimeException error) {
        if (error instanceof ResponseStatusException status) {
            return ResponseEntity.status(status.getStatusCode()).body(status.getBody());
        }
        HttpStatus status = switch (error) {
            case SecurityException ignored -> HttpStatus.FORBIDDEN;
            case IllegalStateException ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, error.getMessage()));
    }
}
