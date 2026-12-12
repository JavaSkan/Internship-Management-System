package Internship.Management.System.internship;
import Internship.Management.System.account.profile.CurrentAccount.Actor;
import Internship.Management.System.account.profile.M5Accounts;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/internships")
public class InternshipController {
    private final InternshipControl internships;
    private final M5Accounts accounts;

    public InternshipController(InternshipControl internships, M5Accounts accounts) {
        this.internships = internships;
        this.accounts = accounts;
    }

    @GetMapping
    public String list(Principal principal, Model model) {
        /*principal ; it acts as an id for the connected user */
        model.addAttribute("internships", internships.list(accounts.requireActive(principal)));
        /*model = panier containing all the info the controleer ld give them to the page "*/
        return "internships/list"; /*we are returning the page */
    }

    @GetMapping("/{id}")
    public String details(@PathVariable long id, Principal principal, Model model) {
        Actor actor = accounts.requireActive(principal);
        Internship internship = internships.details(actor, id);
        model.addAttribute("internship", internship);
        return "internships/details";
    }
}
