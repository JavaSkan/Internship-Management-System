package Internship.Management.System.account.access;

import jakarta.servlet.DispatcherType;
import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.UserType;
import Internship.Management.System.organization.InstitutionalVerificationController;
import Internship.Management.System.organization.InstitutionalVerificationError;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.Http403ForbiddenEntryPoint;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

import java.util.List;
import static org.springframework.security.authorization.AuthorizationManagers.*;
import static org.springframework.security.authorization.AuthorityAuthorizationManager.*;
import static Internship.Management.System.account.UserType.*;
import static Internship.Management.System.account.access.AccessLevel.*;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    static final String STUDENT_DISCOVERY = "STUDENT_DISCOVERY";

    private static AuthorizationManager<RequestAuthorizationContext> gate(UserType role, AccessLevel access) {
        return allOf(hasRole(role.name()), hasAuthority(access.name()));
    }

    @Bean
    HttpSessionSecurityContextRepository sessionSecurityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    HttpSessionCsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SessionAuthenticationStrategy loginSessionStrategy(HttpSessionCsrfTokenRepository csrfTokens) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrfTokens)));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, HttpSessionSecurityContextRepository contexts,
                                            HttpSessionCsrfTokenRepository csrfTokens, AccountRegistry accounts) throws Exception {
        var institutionalApi = PathPatternRequestMatcher.withDefaults()
                .matcher(InstitutionalVerificationController.BASE_PATH + "/**");
        var institutionalAdmin = anyOf(gate(UNIVERSITY_ADMIN, ADMINISTRATION), gate(COMPANY_ADMIN, ADMINISTRATION));
        String requests = InstitutionalVerificationController.REQUESTS_PATH;
        return http
                .securityContext(config -> config.securityContextRepository(contexts))
                .addFilterBefore(new AccountStatusSessionFilter(accounts, institutionalApi), AuthorizationFilter.class)
                .csrf(config -> config.csrfTokenRepository(csrfTokens))
                .exceptionHandling(errors -> errors
                        .defaultAuthenticationEntryPointFor((request, response, failure) ->
                                InstitutionalVerificationError.AUTHENTICATION_REQUIRED.writeTo(response), institutionalApi)
                        .defaultAuthenticationEntryPointFor(new Http403ForbiddenEntryPoint(), AnyRequestMatcher.INSTANCE)
                        .defaultAccessDeniedHandlerFor((request, response, failure) -> {
                            var error = failure instanceof CsrfException ? InstitutionalVerificationError.INVALID_CSRF_TOKEN
                                    : InstitutionalVerificationError.FORBIDDEN;
                            error.writeTo(response);
                        }, institutionalApi)
                        .defaultAccessDeniedHandlerFor(new AccessDeniedHandlerImpl(), AnyRequestMatcher.INSTANCE))
                .requestCache(config -> config.disable())
                .authorizeHttpRequests(routes -> routes
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, requests, requests + "/{userId}",
                                InstitutionalVerificationController.CSRF_PATH).access(institutionalAdmin)
                        .requestMatchers(HttpMethod.POST, requests + "/{userId}/decision").access(institutionalAdmin)
                        .requestMatchers(HttpMethod.GET, "/", LoginController.LOGIN, "/accounts/register",
                                "/accounts/register/options", "/accounts/verify", "/css/**", "/js/**", "/vendor/**").permitAll()
                        .requestMatchers(HttpMethod.POST, LoginController.LOGIN, "/accounts/register",
                                "/accounts/verify", "/accounts/verify/resend").permitAll()
                        .requestMatchers(HttpMethod.GET, LoginController.DASHBOARD).access(anyOf(
                                gate(STUDENT, FULL_ROLE_ACCESS), gate(COMPANY_RECRUITER, FULL_ROLE_ACCESS)))
                        .requestMatchers(HttpMethod.GET, LoginController.RESTRICTED).hasAuthority(RESTRICTED.name())
                        .requestMatchers(HttpMethod.GET, LoginController.ADMINISTRATION).access(anyOf(
                                gate(COMPANY_ADMIN, ADMINISTRATION), gate(UNIVERSITY_ADMIN, ADMINISTRATION)))
                        .requestMatchers(HttpMethod.GET, "/accounts/profile", "/notifications", "/notifications/{id}").authenticated()
                        .requestMatchers(HttpMethod.POST, "/accounts/profile", "/accounts/password", "/accounts/delete",
                                "/notifications/{id}/read", "/notifications/{id}/delete").authenticated()
                        .requestMatchers(HttpMethod.GET, "/offers", "/offers/{id}").access(anyOf(
                                allOf(hasRole(STUDENT.name()), hasAuthority(STUDENT_DISCOVERY)),
                                gate(COMPANY_RECRUITER, FULL_ROLE_ACCESS), gate(UNIVERSITY_ADMIN, ADMINISTRATION)))
                        .requestMatchers(HttpMethod.POST, "/companies/{id}/follow", "/companies/{id}/unfollow")
                                .access(allOf(hasRole(STUDENT.name()), hasAuthority(STUDENT_DISCOVERY)))
                        .requestMatchers(HttpMethod.GET, "/student/applications", "/student/applications/{id}",
                                "/student/documents", "/student/documents/{id}", "/student/internships", "/student/internships/{id}")
                                .access(gate(STUDENT, FULL_ROLE_ACCESS))
                        .requestMatchers(HttpMethod.POST, "/student/applications", "/student/applications/{id}/confirm",
                                "/student/applications/{id}/withdraw", "/student/documents",
                                "/student/documents/{id}/delete", "/student/documents/{id}/select-cv")
                                .access(gate(STUDENT, FULL_ROLE_ACCESS))
                        .requestMatchers(HttpMethod.GET, "/recruiter/offers", "/recruiter/offers/{id}",
                                "/recruiter/applications", "/recruiter/applications/{id}",
                                "/recruiter/applications/{id}/documents/{documentId}",
                                "/recruiter/internships", "/recruiter/internships/{id}", "/recruiter/students/{id}")
                                .access(gate(COMPANY_RECRUITER, FULL_ROLE_ACCESS))
                        .requestMatchers(HttpMethod.POST, "/recruiter/offers", "/recruiter/offers/{id}/edit",
                                "/recruiter/offers/{id}/close", "/recruiter/offers/{id}/reopen", "/recruiter/offers/{id}/delete",
                                "/recruiter/applications/{id}/accept", "/recruiter/applications/{id}/reject",
                                "/recruiter/internships/{id}/cancel").access(gate(COMPANY_RECRUITER, FULL_ROLE_ACCESS))
                        .requestMatchers(HttpMethod.GET, "/companies/new").access(gate(COMPANY_ADMIN, ORGANIZATION_CREATION))
                        .requestMatchers(HttpMethod.POST, "/companies").access(gate(COMPANY_ADMIN, ORGANIZATION_CREATION))
                        .requestMatchers(HttpMethod.GET, "/universities/new").access(gate(UNIVERSITY_ADMIN, ORGANIZATION_CREATION))
                        .requestMatchers(HttpMethod.POST, "/universities").access(gate(UNIVERSITY_ADMIN, ORGANIZATION_CREATION))
                        .requestMatchers(HttpMethod.GET, "/company-admin/recruiters", "/company-admin/recruiters/{id}",
                                "/company-admin/offers", "/company-admin/organization")
                                .access(gate(COMPANY_ADMIN, ADMINISTRATION))
                        .requestMatchers(HttpMethod.POST, "/company-admin/recruiters/{id}/verify",
                                "/company-admin/recruiters/{id}/reject", "/company-admin/recruiters/{id}/delete",
                                "/company-admin/offers/reassign", "/company-admin/organization/edit",
                                "/company-admin/organization/close", "/company-admin/organization/transfer")
                                .access(gate(COMPANY_ADMIN, ADMINISTRATION))
                        .requestMatchers(HttpMethod.GET, "/university-admin/students", "/university-admin/students/{id}",
                                "/university-admin/applications", "/university-admin/applications/{id}",
                                "/university-admin/internships", "/university-admin/internships/{id}",
                                "/university-admin/succession", "/university-admin/succession/{id}", "/university-admin/organization")
                                .access(gate(UNIVERSITY_ADMIN, ADMINISTRATION))
                        .requestMatchers(HttpMethod.POST, "/university-admin/students/{id}/verify",
                                "/university-admin/students/{id}/reject", "/university-admin/students/{id}/delete",
                                "/university-admin/applications/{id}/approve", "/university-admin/applications/{id}/reject",
                                "/university-admin/offers/{id}/repost", "/university-admin/offers/{id}/remove-repost",
                                "/university-admin/succession/{id}/accept", "/university-admin/succession/{id}/reject",
                                "/university-admin/organization/edit", "/university-admin/organization/close")
                                .access(gate(UNIVERSITY_ADMIN, ADMINISTRATION))
                        .anyRequest().denyAll())
                .logout(config -> config.logoutSuccessUrl("/accounts/login?logout"))
                .build();
    }
}
