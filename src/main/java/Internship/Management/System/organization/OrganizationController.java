package Internship.Management.System.organization;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.User;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.access.LoginControl;
import Internship.Management.System.account.access.AccessLevel;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.security.Principal;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/organizations")
public class OrganizationController {

    private final OrganizationControl organizationControl;
    private final AccountRegistry accountRegistry;
    private final LoginControl loginControl;

    public OrganizationController(
            OrganizationControl organizationControl,
            AccountRegistry accountRegistry,
            LoginControl loginControl) {
        this.organizationControl = organizationControl;
        this.accountRegistry = accountRegistry;
        this.loginControl = loginControl;
    }

    private Administrator requireAdministrator(
            Principal principal, AccessLevel requiredAccess) {

        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        User user = accountRegistry.findByEmail(principal.getName());

        if (!(user instanceof Administrator administrator)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        AccessLevel access =
                loginControl.determineAccessLevel(administrator.getAccountContext());

        if (access != requiredAccess) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        return administrator;
    }

    @GetMapping("/create")
    public String showCreationForm(Principal principal, Model model) {
        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ORGANIZATION_CREATION);

        model.addAttribute("company", administrator instanceof CompanyAdmin);

        model.addAttribute("organizationData",
                new OrganizationPageData("", "", "", "", "", "", ""));

        return "organizations/form";
    }

    @PostMapping("/create")
    public String submitCreationForm(
            @ModelAttribute("organizationData") OrganizationPageData data,
            Principal principal,
            Model model) {

        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ORGANIZATION_CREATION);

        try {
            organizationControl.createOrganization(
                    administrator, data, AccessLevel.ORGANIZATION_CREATION);

            return "redirect:/organizations/own";
        } catch (IllegalArgumentException e) {
            model.addAttribute("company", administrator instanceof CompanyAdmin);
            model.addAttribute("error", e.getMessage());

            return "organizations/form";
        }
    }

    @GetMapping("/own")
    public String showOwnPage(Principal principal, Model model) {
        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ADMINISTRATION);

        try {
            Organization organization = organizationControl.loadOwnPage(
                    administrator, AccessLevel.ADMINISTRATION);

            model.addAttribute("organizationData", organization.getPageData());
            model.addAttribute("company", administrator instanceof CompanyAdmin);

            return "organizations/details";
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/edit")
    public String showEditForm(Principal principal, Model model) {
        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ADMINISTRATION);

        try {
            Organization organization = organizationControl.loadOwnPage(
                    administrator, AccessLevel.ADMINISTRATION);

            model.addAttribute("organizationData", organization.getPageData());
            model.addAttribute("company", administrator instanceof CompanyAdmin);
            model.addAttribute("editing", true);

            return "organizations/form";
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/edit")
    public String submitEditForm(
            @ModelAttribute("organizationData") OrganizationPageData changes,
            Principal principal,
            Model model) {

        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ADMINISTRATION);

        try {
            organizationControl.editOrganizationPage(
                    administrator, changes, AccessLevel.ADMINISTRATION);

            return "redirect:/organizations/own";
        } catch (IllegalArgumentException e) {
            model.addAttribute("company", administrator instanceof CompanyAdmin);
            model.addAttribute("editing", true);
            model.addAttribute("error", e.getMessage());

            return "organizations/form";
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/delete")
    public String deleteOrganization(
            @RequestParam(name = "confirmed", defaultValue = "false")
            boolean confirmed,
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirect) {

        Administrator administrator = requireAdministrator(
                principal, AccessLevel.ADMINISTRATION);

        if (!confirmed) {
            redirect.addFlashAttribute(
                    "error", "Confirm organization closure.");

            return "redirect:/organizations/own";
        }

        try {
            organizationControl.deleteOrganization(
                    administrator, AccessLevel.ADMINISTRATION);
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/organizations/own";
        }

        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        return "redirect:/login";
    }
}