package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;

/** SD01 presentation adapter. Views and browser interaction are exclusively M2-owned. */
@Controller
@RequestMapping("/accounts/register")
public class RegistrationController {
    private static final String VIEW = "accounts/register";
    private final RegistrationControl control;
    public RegistrationController(RegistrationControl control) { this.control = control; }

    @InitBinder("registrationForm")
    void configureBinding(WebDataBinder binder) {
        binder.setAllowedFields("userType", "firstName", "lastName", "email", "password", "phoneNumber",
                "studentNumber", "academicYear", "specialization", "organizationMode", "organizationId");
        binder.setAutoGrowNestedPaths(false);
    }

    @GetMapping
    public String showForm(Model model) {
        if (!model.containsAttribute("registrationForm")) model.addAttribute("registrationForm", new RegistrationForm());
        populateModel(model);
        return VIEW;
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public String register(@ModelAttribute("registrationForm") RegistrationForm form, BindingResult binding,
                           Model model, RedirectAttributes redirect, HttpServletResponse response) {
        populateModel(model);
        try {
            if (binding.hasErrors()) {
                model.addAttribute("registrationErrors", List.of("Check the account type, organization mode and organization identifier."));
                return VIEW;
            }
            RegistrationData data;
            try { data = form.toRegistrationData(); }
            catch (IllegalArgumentException | NullPointerException invalidContext) {
                model.addAttribute("registrationErrors", List.of("Check the organization mode and organization identifier."));
                return VIEW;
            }
            RegistrationResult result = control.register(data);
            model.addAttribute("registrationResult", result);
            if (result.status() == RegistrationResult.Status.VALIDATION_ERROR) {
                model.addAttribute("registrationErrors", result.errors());
                return VIEW;
            }
            // Both delivery outcomes retain a pending registration. Refresh must not resubmit it.
            redirect.addFlashAttribute("registrationResult", result);
            redirect.addFlashAttribute("registrationForm", form);
            return "redirect:/accounts/register";
        } catch (UnsupportedOperationException unavailable) {
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            model.addAttribute("registrationUnavailable", true);
            model.addAttribute("registrationErrors", List.of("Registration is temporarily unavailable. Please try again later."));
            return VIEW;
        } finally {
            // The same sanitized object is used by the view or flash map. Never echo the password.
            form.setPassword(null);
        }
    }

    @GetMapping(value = "/options", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<RegistrationOrganizations.Option> organizationOptions(@RequestParam UserType userType,
            @RequestParam RegistrationContext.OrganizationMode organizationMode) {
        control.selectOrganizationMode(userType, organizationMode);
        if (organizationMode == RegistrationContext.OrganizationMode.NEW_ORGANIZATION) return List.of();
        return userType == UserType.COMPANY_RECRUITER
                ? control.listCompaniesForRegistration() : control.listUniversitiesForRegistration();
    }

    @ExceptionHandler(UnsupportedOperationException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> unavailableOptions() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "Organization options are temporarily unavailable."));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> invalidSelection() {
        return ResponseEntity.badRequest().body(Map.of("error", "Invalid account type or organization mode."));
    }
    private void populateModel(Model model) {
        model.addAttribute("userTypes", UserType.values());
        model.addAttribute("organizationModes", RegistrationContext.OrganizationMode.values());
        model.addAttribute("registrationUnavailable", false);
        var result = model.asMap().get("registrationResult");
        model.addAttribute("registrationErrors", result instanceof RegistrationResult registration ? registration.errors() : List.of());
    }
}
