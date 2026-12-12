package Internship.Management.System.account.access;

import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Core authentication beans only: no HTTP filter chain or session configuration. */
@Configuration
public class CredentialConfiguration {
    @Bean
    public DaoAuthenticationProvider credentialAuthenticationProvider(RegistryUserDetailsService details, PasswordEncoder encoder) {
        var provider=new DaoAuthenticationProvider(details);
        provider.setPasswordEncoder(encoder);
        provider.setHideUserNotFoundExceptions(true);
        return provider;
    }
    @Bean
    public AuthenticationManager credentialAuthenticationManager(
            @Qualifier("credentialAuthenticationProvider") DaoAuthenticationProvider provider) {
        var manager=new ProviderManager(provider);
        manager.setEraseCredentialsAfterAuthentication(true);
        return manager;
    }
}
