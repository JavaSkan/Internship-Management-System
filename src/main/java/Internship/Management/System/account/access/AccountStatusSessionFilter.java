package Internship.Management.System.account.access;

import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.UserType;
import Internship.Management.System.organization.InstitutionalVerificationError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Expire stale SD03 permissions before authorizing a request. */
final class AccountStatusSessionFilter extends OncePerRequestFilter {
    private final UserRepository users;
    private final RequestMatcher institutionalApi;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    AccountStatusSessionFilter(UserRepository users, RequestMatcher institutionalApi) {
        this.users = users;
        this.institutionalApi = institutionalApi;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal account
                && users.findVerifiedAccountStatus(account.getUserId())
                        .filter(status -> {
                            var context = account.getAccountContext();
                            return (context.userType() != UserType.STUDENT && context.userType() != UserType.COMPANY_RECRUITER)
                                    || status == context.accountStatus();
                        }).isEmpty()) {
            logout.logout(request, response, authentication);
            if (institutionalApi.matches(request)) {
                InstitutionalVerificationError.AUTHENTICATION_REQUIRED.writeTo(response);
            } else {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            }
            return;
        }
        chain.doFilter(request, response);
    }
}
