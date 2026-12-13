package Internship.Management.System.offer;

import java.security.Principal;
import java.util.List;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/companies")
public class FollowController {
    public record FollowState(boolean following) { }

    private final FollowControl follows;

    public FollowController(FollowControl follows) {
        this.follows = follows;
    }

    @GetMapping("/following")
    public List<FollowControl.CompanySummary> following(Principal principal) {
        return follows.followedCompanies(principal);
    }

    @GetMapping("/{companyId:[0-9]+}")
    public FollowControl.CompanyPage companyPage(@PathVariable long companyId, Principal principal) {
        return follows.companyPage(principal, companyId);
    }

    @GetMapping("/{companyId:[0-9]+}/follow")
    public FollowState status(@PathVariable long companyId, Principal principal) {
        return new FollowState(follows.isFollowing(principal, companyId));
    }

    @PostMapping("/{companyId:[0-9]+}/follow")
    public FollowState follow(@PathVariable long companyId, Principal principal) {
        follows.follow(principal, companyId);
        return new FollowState(true);
    }

    @PostMapping("/{companyId:[0-9]+}/unfollow")
    public FollowState unfollow(@PathVariable long companyId, Principal principal) {
        follows.unfollow(principal, companyId);
        return new FollowState(false);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getBody());
    }
}
