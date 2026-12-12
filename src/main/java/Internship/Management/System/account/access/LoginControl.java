package Internship.Management.System.account.access;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.*;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import static Internship.Management.System.account.access.CredentialValidationResult.Status.*;

/** SD03 credential stage only. No access level, SecurityContext or session is created. */
@Service
public class LoginControl {
    private final AuthenticationManager authenticationManager;
    public LoginControl(@Qualifier("credentialAuthenticationManager") AuthenticationManager authenticationManager) {
        this.authenticationManager=authenticationManager;
    }
    /** Explicit arguments keep the UML input-validation helper stateless. */
    public boolean validateInput(String email,String password) {
        return email!=null && email.strip().length()<=255
                && email.strip().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                && password!=null && !password.isBlank()
                && password.getBytes(StandardCharsets.UTF_8).length<=72;
    }
    public CredentialValidationResult validateCredentials(String email,String password) {
        if(!validateInput(email,password)) return CredentialValidationResult.failure(INVALID_INPUT);
        var attempt=UsernamePasswordAuthenticationToken.unauthenticated(email.strip().toLowerCase(Locale.ROOT),password);
        org.springframework.security.core.Authentication authenticated=null;
        try {
            authenticated=authenticationManager.authenticate(attempt);
            if(authenticated==null || !authenticated.isAuthenticated() || !(authenticated.getPrincipal() instanceof AccountPrincipal principal))
                throw new IllegalStateException("Credential manager returned an unsupported principal");
            return new CredentialValidationResult(VALID_CREDENTIALS,principal.getUserId(),principal.getAccountContext());
        } catch(DisabledException unverified) {
            return CredentialValidationResult.failure(EMAIL_NOT_VERIFIED);
        } catch(BadCredentialsException | org.springframework.security.core.userdetails.UsernameNotFoundException invalid) {
            return CredentialValidationResult.failure(INVALID_CREDENTIALS);
        } finally {
            attempt.eraseCredentials();
            if(authenticated instanceof CredentialsContainer container) container.eraseCredentials();
        }
    }
}
