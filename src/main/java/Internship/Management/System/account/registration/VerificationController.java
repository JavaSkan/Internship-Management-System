package Internship.Management.System.account.registration;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Public SD02 entry points. The email link opens a confirmation form before consuming a token. */
@Controller
@RequestMapping("/accounts/verify")
public class VerificationController {
    private static final String VIEW = "accounts/verification-result";
    private final VerificationControl verification;

    public VerificationController(VerificationControl verification) {
        this.verification = verification;
    }

    @GetMapping
    public String showForm(@RequestParam(name = "token", required = false) String token,
                           Model model, HttpServletResponse response) {
        protectResponse(response);
        if (token != null && token.matches("[A-Za-z0-9_-]{43}")) {
            model.addAttribute("verificationToken", token);
        }
        return VIEW;
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public String verify(@RequestParam(name = "token", required = false) String token,
                         Model model, HttpServletResponse response) {
        protectResponse(response);
        model.addAttribute("verificationStatus", verification.verifyEmail(token).status());
        return VIEW;
    }

    @PostMapping(value = "/resend", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public String resend(@RequestParam(name = "email", required = false) String email,
                         Model model, HttpServletResponse response) {
        protectResponse(response);
        verification.resendVerificationEmail(email);
        // The public response must not reveal which addresses have pending registrations.
        model.addAttribute("resendSubmitted", true);
        return VIEW;
    }

    private void protectResponse(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
