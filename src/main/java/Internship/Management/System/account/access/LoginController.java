package Internship.Management.System.account.access;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import Internship.Management.System.account.UserType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** SD03 form entry point for M2's login view. */
@Controller
public class LoginController {
    static final String LOGIN = "/accounts/login";
    static final String DASHBOARD = "/accounts/dashboard";
    static final String RESTRICTED = "/accounts/restricted";
    static final String ADMINISTRATION = "/accounts/administration";
    private final LoginControl loginControl;

    public LoginController(LoginControl loginControl) {
        this.loginControl = loginControl;
    }

    @GetMapping(LOGIN)
    public String showForm(HttpServletRequest request, Model model) {
        model.addAttribute("loggedOut", request.getParameterMap().containsKey("logout"));
        return "accounts/login";
    }

    @PostMapping(path = LOGIN, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public String login(@RequestParam(name = "email", required = false) String email,
                        @RequestParam(name = "password", required = false) String password,
                        Model model, HttpServletResponse response) {
        model.addAttribute("loggedOut", false);
        Session session;
        try {
            session = loginControl.login(email, password);
        } catch (LoginControl.InvalidLoginInputException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("loginErrorCode", "INVALID_INPUT");
            model.addAttribute("loginError", invalid.getMessage());
            return "accounts/login";
        } catch (BadCredentialsException invalid) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            model.addAttribute("loginErrorCode", "INVALID_CREDENTIALS");
            model.addAttribute("loginError", "Invalid email or password.");
            return "accounts/login";
        }
        String destination = switch (session.getAccess()) {
            case FULL_ROLE_ACCESS -> DASHBOARD;
            case RESTRICTED -> RESTRICTED;
            case ADMINISTRATION -> ADMINISTRATION;
            case ORGANIZATION_CREATION -> switch (userType(SecurityContextHolder.getContext().getAuthentication())) {
                case COMPANY_ADMIN -> "/companies/new";
                case UNIVERSITY_ADMIN -> "/universities/new";
                default -> RESTRICTED;
            };
        };
        return "redirect:" + destination;
    }

    @GetMapping(DASHBOARD)
    public String dashboard(Authentication authentication, Model model) {
        return landing(authentication, model, "accounts/dashboard");
    }

    @GetMapping(RESTRICTED)
    public String restricted(Authentication authentication, Model model) {
        return landing(authentication, model, "accounts/restricted");
    }

    @GetMapping(ADMINISTRATION)
    public String administration(Authentication authentication, Model model) {
        return landing(authentication, model, "accounts/administration");
    }

    private String landing(Authentication authentication, Model model, String view) {
        Session session = (Session) authentication.getPrincipal();
        model.addAttribute("userType", userType(authentication));
        model.addAttribute("accessLevel", session.getAccess());
        model.addAttribute("userId", session.getUserId());
        return view;
    }

    private UserType userType(Authentication authentication) {
        for (UserType role : UserType.values()) {
            if (authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role.name()))) {
                return role;
            }
        }
        throw new IllegalStateException("IMS authentication requires a user type");
    }
}
