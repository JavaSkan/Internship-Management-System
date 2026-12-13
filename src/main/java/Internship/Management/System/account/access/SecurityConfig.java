package Internship.Management.System.account.access;

import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.UserType;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.web.filter.OncePerRequestFilter;

import static Internship.Management.System.account.UserType.*;
import static Internship.Management.System.account.access.AccessLevel.*;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    // Page shells and redirects carry no account data. Their APIs enforce authorization separately.
    private static final String[] PUBLIC_PAGES = {
            "/", "/index.html", "/accounts/*.html", "/applications/*.html", "/companies/*.html",
            "/documents/*.html", "/internships/*.html", "/notifications/*.html", "/offers/*.html",
            "/organizations/*.html", "/css/**", "/js/**",
            "/images/**", "/vendor/**", "/favicon.ico",
            "/login", "/accounts/login", "/accounts/register",
            "/offers", "/offers/assigned", "/offers/publish", "/offers/reassign",
            "/offers/{id:[0-9]+}", "/offers/{id:[0-9]+}/edit",
            "/organizations/create", "/organizations/own", "/organizations/edit",
            "/notifications", "/notifications/{id:[0-9]+}"
    };

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    ServletListenerRegistrationBean<HttpSessionEventPublisher> sessionEvents() {
        return new ServletListenerRegistrationBean<>(new HttpSessionEventPublisher());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Qualifier("credentialAuthenticationManager") AuthenticationManager credentials,
            SessionRegistry sessions, UserRepository users, LoginControl login) throws Exception {
        var student = gate(login, STUDENT, FULL_ROLE_ACCESS);
        var recruiter = gate(login, COMPANY_RECRUITER, FULL_ROLE_ACCESS);
        var companyAdmin = gate(login, COMPANY_ADMIN, ADMINISTRATION);
        var universityAdmin = gate(login, UNIVERSITY_ADMIN, ADMINISTRATION);
        var admin = access(login, account -> account.level() == ADMINISTRATION);
        var organizationCreation = access(login, account -> account.level() == ORGANIZATION_CREATION);
        var organizationPage = access(login, account -> account.level() == ADMINISTRATION
                || account.level() == ORGANIZATION_CREATION);
        var discovery = access(login, LoginControl.RouteAccess::studentDiscovery);
        var offerReaders = access(login, account -> account.studentDiscovery()
                || (account.role() == COMPANY_RECRUITER && account.level() == FULL_ROLE_ACCESS)
                || (account.role() == COMPANY_ADMIN && account.level() == ADMINISTRATION));
        var applicationParticipants = access(login, account -> account.level() == FULL_ROLE_ACCESS
                || (account.role() == UNIVERSITY_ADMIN && account.level() == ADMINISTRATION));
        var applicationReviewers = access(login, account ->
                (account.role() == COMPANY_RECRUITER && account.level() == FULL_ROLE_ACCESS)
                || (account.role() == UNIVERSITY_ADMIN && account.level() == ADMINISTRATION));

        return http.authenticationManager(attempt -> {
                    if (!(attempt.getCredentials() instanceof String password)
                            || !login.validateInput(attempt.getName(), password)) {
                        throw new BadCredentialsException("Invalid credentials");
                    }
                    return credentials.authenticate(attempt);
                })
                .csrf(CsrfConfigurer::spa)
                .requestCache(RequestCacheConfigurer::disable)
                .sessionManagement(session -> session.maximumSessions(-1).sessionRegistry(sessions)
                        .expiredSessionStrategy(event -> event.getResponse().sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .addFilterBefore(new RevokedAccountFilter(users), AuthorizationFilter.class)
                .authorizeHttpRequests(rules -> rules
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_PAGES).permitAll()
                        .requestMatchers(HttpMethod.HEAD, PUBLIC_PAGES).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf",
                                "/api/registration/universities", "/api/registration/companies", "/api/registration/options",
                                "/api/registration/verify", "/accounts/register/universities",
                                "/accounts/register/companies", "/accounts/register/options", "/accounts/register/verify",
                                "/accounts/verify").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/registration",
                                "/api/registration/resend", "/api/registration/verify", "/accounts/register",
                                "/accounts/register/verify", "/accounts/register/resend").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/profile", "/api/profile/picture",
                                "/api/accounts/me/deletion-eligibility", "/api/accounts/{accountId}/deletion-eligibility",
                                "/notifications/data", "/notifications/{id}/data").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout", "/api/profile", "/api/profile/password",
                                "/api/profile/picture", "/api/profile/picture/remove",
                                "/api/accounts/me/delete", "/api/accounts/{accountId}/delete",
                                "/notifications/{id}/remove", "/notifications/{id}/delete").authenticated()
                        .requestMatchers(HttpMethod.GET, "/companies/following", "/companies/{id:[0-9]+}", "/companies/{id}/follow").access(discovery)
                        .requestMatchers(HttpMethod.POST, "/companies/{id}/follow", "/companies/{id}/unfollow").access(discovery)
                        .requestMatchers(HttpMethod.GET, "/api/offers/reassign").access(companyAdmin)
                        .requestMatchers(HttpMethod.POST, "/api/offers/reassign").access(companyAdmin)
                        .requestMatchers(HttpMethod.GET, "/api/offers", "/api/offers/{id}").access(offerReaders)
                        .requestMatchers(HttpMethod.GET, "/api/offers/{id}/management").access(recruiter)
                        .requestMatchers(HttpMethod.POST, "/api/offers", "/api/offers/{id}/edit",
                                "/api/offers/{id}/close", "/api/offers/{id}/reopen", "/api/offers/{id}/delete").access(recruiter)
                        .requestMatchers(HttpMethod.GET, "/api/applications/form", "/documents", "/documents/{id}/view").access(student)
                        .requestMatchers(HttpMethod.POST, "/api/applications", "/api/applications/{id}/confirm",
                                "/api/applications/{id}/withdraw", "/documents/upload", "/documents/{id}/select-cv",
                                "/documents/{id}/delete").access(student)
                        .requestMatchers(HttpMethod.GET, "/api/applications", "/api/applications/{id}",
                                "/api/applications/{id}/documents/{documentId}", "/api/internships",
                                "/api/internships/{id}", "/documents/submitted/{id}/view").access(applicationParticipants)
                        .requestMatchers(HttpMethod.POST, "/api/applications/{id}/decision").access(applicationReviewers)
                        .requestMatchers(HttpMethod.POST, "/api/internships/{id}/cancel").access(recruiter)
                        .requestMatchers(HttpMethod.GET, "/organizations/data").access(organizationPage)
                        .requestMatchers(HttpMethod.POST, "/organizations/create").access(organizationCreation)
                        .requestMatchers(HttpMethod.GET, "/organizations/member-requests", "/organizations/members",
                                "/organizations/successors").access(admin)
                        .requestMatchers(HttpMethod.POST, "/organizations/edit", "/organizations/delete",
                                "/organizations/member-requests/{id}", "/organizations/successors/{id}").access(admin)
                        .requestMatchers(HttpMethod.GET, "/universities/own/reposts").access(universityAdmin)
                        .requestMatchers(HttpMethod.POST, "/universities/{universityId}/reposts",
                                "/universities/{universityId}/reposts/{offerId}/remove").access(universityAdmin)
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, error) ->
                        response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .formLogin(form -> form.loginPage("/accounts/login.html").loginProcessingUrl("/api/auth/login")
                        .successHandler((request, response, authentication) -> response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler((request, response, error) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(HttpServletResponse.SC_NO_CONTENT)))
                .build();
    }

    private static AuthorizationManager<RequestAuthorizationContext> gate(LoginControl login, UserType role, AccessLevel level) {
        return access(login, account -> account.role() == role && account.level() == level);
    }

    private static AuthorizationManager<RequestAuthorizationContext> access(
            LoginControl login, Predicate<LoginControl.RouteAccess> allowed) {
        return (authentication, request) -> {
            var current = authentication.get();
            boolean authorized = current != null && current.isAuthenticated()
                    && current.getPrincipal() instanceof AccountPrincipal principal
                    && login.routeAccess(principal).filter(allowed).isPresent();
            return new AuthorizationDecision(authorized);
        };
    }

    private static class RevokedAccountFilter extends OncePerRequestFilter {
        private final UserRepository users;
        private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

        RevokedAccountFilter(UserRepository users) {
            this.users = users;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal account
                    && !users.existsByUserIdAndEmailVerifiedTrue(account.getUserId())) {
                logout.logout(request, response, authentication);
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
