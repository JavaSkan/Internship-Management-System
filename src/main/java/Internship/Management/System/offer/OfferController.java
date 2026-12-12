package Internship.Management.System.offer;

import Internship.Management.System.internship.InternshipType;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/offers")
public class OfferController {

    private final IOfferManagement offerControl;

    public OfferController(IOfferManagement offerControl) {
        this.offerControl = offerControl;
    }

    @GetMapping
    public String browseOffers(
            Principal principal,
            @RequestParam(name = "q", required = false)
            String keyword,
            @RequestParam(required = false)
            InternshipType internshipType,
            @RequestParam(required = false)
            String location,
            Model model) {

        OfferFilters filters =
                new OfferFilters(internshipType, location);

        model.addAttribute(
                "offers",
                offerControl.searchOpenOffers(
                        principal, keyword, filters));

        model.addAttribute("keyword", keyword);
        model.addAttribute("filters", filters);
        model.addAttribute("internshipTypes", InternshipType.values());

        return "offers/list";
    }

    @GetMapping("/{id}")
    public String viewOffer(
            @PathVariable("id") Long id,
            Principal principal,
            Model model) {

        OfferView offer = offerControl
                .getOpenOfferDetails(principal, id)
                .orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND));

        model.addAttribute("offer", offer);

        return "offers/details";
    }

    @GetMapping("/assigned")
    public String viewAssignedOffers(
            Principal principal, Model model) {

        model.addAttribute(
                "offers",
                offerControl.getAssignedOffers(principal));

        model.addAttribute("assigned", true);

        return "offers/list";
    }

    @GetMapping("/publish")
    public String showPublicationForm(
            Principal principal, Model model) {

        if (!offerControl.canPublishOffer(principal)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        model.addAttribute("offerDetails", new OfferDetails());
        model.addAttribute("internshipTypes", InternshipType.values());
        model.addAttribute("editing", false);

        return "offers/form";
    }

    @PostMapping("/publish")
    public String publishOffer(
            Principal principal,
            @ModelAttribute("offerDetails") OfferDetails details,
            Model model) {

        try {
            OfferView offer =
                    offerControl.publishOffer(principal, details);

            return "redirect:/offers/" + offer.offerId();
        } catch (IllegalArgumentException e) {

            model.addAttribute("error", e.getMessage());
            model.addAttribute("internshipTypes", InternshipType.values());
            model.addAttribute("editing", false);

            return "offers/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable("id") Long id,
            Principal principal,
            Model model) {

        OfferManagementDetails management =
                offerControl.getManagementDetails(principal, id);

        OfferView offer = management.offer();

        OfferDetails details = new OfferDetails();

        details.setTitle(offer.title());
        details.setDescription(offer.description());
        details.setRequirements(offer.requirements());
        details.setLocation(offer.location());
        details.setInternshipType(offer.internshipType());
        details.setStartDate(offer.startDate());
        details.setEndDate(offer.endDate());

        model.addAttribute("offerDetails", details);
        model.addAttribute("offerId", id);
        model.addAttribute("editing", true);
        model.addAttribute("datesLocked", management.datesLocked());
        model.addAttribute("internshipTypes", InternshipType.values());

        return "offers/form";
    }

    @PostMapping("/{id}/edit")
    public String editOffer(
            @PathVariable("id") Long id,
            Principal principal,
            @ModelAttribute("offerDetails") OfferDetails details,
            RedirectAttributes redirect) {

        try {
            offerControl.editOffer(principal, id, details);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());

            return "redirect:/offers/" + id + "/edit";
        }

        return "redirect:/offers/assigned";
    }

    @PostMapping("/{id}/close")
    public String closeOffer(
            @PathVariable("id") Long id,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            offerControl.closeOffer(principal, id);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/offers/assigned";
    }

    @PostMapping("/{id}/reopen")
    public String reopenOffer(
            @PathVariable("id") Long id,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            offerControl.reopenOffer(principal, id);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/offers/assigned";
    }

    @PostMapping("/{id}/delete")
    public String deleteOffer(
            @PathVariable("id") Long id,
            @RequestParam(defaultValue = "false") boolean confirmed,
            Principal principal,
            RedirectAttributes redirect) {

        try {
            offerControl.deleteOffer(principal, id, confirmed);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/offers/assigned";
    }

    @GetMapping("/reassign")
    public String showReassignmentForm(
            Principal principal, Model model) {

        OfferReassignmentOptions options =
                offerControl.getReassignmentOptions(principal);

        model.addAttribute("offers", options.offers());
        model.addAttribute("recruiterIds", options.recruiterIds());

        return "offers/reassign";
    }

    @PostMapping("/reassign")
    public String reassignOffers(
            Principal principal,
            @RequestParam("offerIds") List<Long> offerIds,
            @RequestParam("targetRecruiterId") UUID targetRecruiterId,
            RedirectAttributes redirect) {

        try {
            offerControl.reassignOffers(
                    principal, offerIds, targetRecruiterId);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/offers/reassign";
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ResponseBody
    public String accessDenied(SecurityException exception) {
        return exception.getMessage();
    }
}