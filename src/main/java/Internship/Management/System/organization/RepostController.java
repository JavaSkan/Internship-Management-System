package Internship.Management.System.organization;

import java.net.URI;
import java.security.Principal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/universities")
public class RepostController {
    private static final URI MANAGEMENT_PAGE = URI.create("/organizations/reposts.html");
    private final PageControl pages;

    public RepostController(PageControl pages) {
        this.pages = pages;
    }

    @GetMapping("/own/reposts")
    public PageControl.RepostPage getOwnPage(Principal principal) {
        return pages.getOwnRepostPage(principal);
    }

    @PostMapping("/{universityId}/reposts")
    public ResponseEntity<Void> repost(@PathVariable long universityId, @RequestParam long offerId,
                                      @RequestHeader(value = HttpHeaders.ACCEPT, defaultValue = MediaType.TEXT_HTML_VALUE) String accept,
                                      Principal principal) {
        pages.repost(principal, universityId, offerId);
        return result(accept);
    }

    @PostMapping("/{universityId}/reposts/{offerId}/remove")
    public ResponseEntity<Void> remove(@PathVariable long universityId, @PathVariable long offerId,
                                      @RequestHeader(value = HttpHeaders.ACCEPT, defaultValue = MediaType.TEXT_HTML_VALUE) String accept,
                                      Principal principal) {
        pages.removeRepost(principal, universityId, offerId);
        return result(accept);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getBody());
    }

    private static ResponseEntity<Void> result(String accept) {
        if (MediaType.parseMediaTypes(accept).stream().anyMatch(MediaType.APPLICATION_JSON::equalsTypeAndSubtype)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(MANAGEMENT_PAGE).build();
    }
}
