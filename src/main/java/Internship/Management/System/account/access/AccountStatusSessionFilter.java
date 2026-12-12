package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountRegistry;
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
    private final AccountRegistry accounts;
    private final RequestMatcher institutionalApi;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    AccountStatusSessionFilter(AccountRegistry accounts, RequestMatcher institutionalApi) {
        this.accounts = accounts;
        this.institutionalApi = institutionalApi;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Session session
                && (session.accountStatusAtLogin() == null
                    || accounts.findAccountStatus(session.getUserId()).orElse(null) != session.accountStatusAtLogin())) {
            logout.logout(request, response, authentication);
            if (institutionalApi.matches(request)) {
                InstitutionalVerificationError.AUTHENTICATION_REQUIRED.writeTo(response);
            } else {
                response.sendRedirect(request.getContextPath() + LoginController.LOGIN);
            }
            return;
        }
        chain.doFilter(request, response);
    }
}
