package Internship.Management.System.account;

import Internship.Management.System.account.access.AccountPrincipal;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.internship.InternshipControl;
import Internship.Management.System.internship.InternshipRepository;
import Internship.Management.System.internship.InternshipView;
import org.springframework.data.repository.CrudRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Adapts actor methods with UML signatures to the transactional controls used by MVC. */
record AccountRequest(Authentication principal, WebApplicationContext context) {
    static AccountRequest forUser(User actor) {
        AccountRequest request = current();
        if (!actor.getUserId().equals(((AccountPrincipal) request.principal().getPrincipal()).getUserId())) {
            throw new AccessDeniedException("The operation requires the signed-in account");
        }
        return request;
    }

    static AccountRequest current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal)) {
            throw new AccessDeniedException("The operation requires the signed-in account");
        }
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request)) {
            throw new IllegalStateException("The operation requires an active MVC request");
        }
        return new AccountRequest(authentication, WebApplicationContextUtils
                .getRequiredWebApplicationContext(request.getRequest().getServletContext()));
    }

    <T> T service(Class<T> type) {
        return context.getBean(type);
    }

    List<Internship> internships() {
        var control = service(InternshipControl.class);
        var ids = control.getInternships(control.authenticatedAccount(principal), false)
                .internships().stream().map(InternshipView.Summary::id).toList();
        return records(service(InternshipRepository.class), ids, Internship::getInternshipId);
    }

    static <T, ID> List<T> records(CrudRepository<T, ID> repository, List<ID> ids, Function<T, ID> key) {
        var found = new HashMap<ID, T>();
        repository.findAllById(ids).forEach(record -> found.put(key.apply(record), record));
        return ids.stream().map(found::get).filter(Objects::nonNull).toList();
    }
}
