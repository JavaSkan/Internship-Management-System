package Internship.Management.System.account.access;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** SD03 form entry point for M2's login view. */
@Controller
@RequestMapping("/accounts/login")
public class LoginController {
    private final LoginControl loginControl;

    public LoginController(LoginControl loginControl) {
        this.loginControl = loginControl;
    }

    @GetMapping
    public String showForm() {
        return "accounts/login";
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public String login(@RequestParam(name = "email", required = false) String email,
                        @RequestParam(name = "password", required = false) String password,
                        Model model, HttpServletResponse response) {
        try {
            loginControl.login(email, password);
        } catch (BadCredentialsException invalid) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            model.addAttribute("loginError", "Invalid email or password.");
            return "accounts/login";
        }
        return "redirect:/";
    }
}
