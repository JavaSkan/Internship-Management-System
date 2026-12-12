package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountRegistry;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Shared Spring Security lookup; no password comparison or access decisions here. */
@Service
public class RegistryUserDetailsService implements UserDetailsService {
    private final AccountRegistry registry;
    public RegistryUserDetailsService(AccountRegistry registry) { this.registry=registry; }
    @Override @Transactional(readOnly=true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return registry.findByEmail(email).map(AccountPrincipal::new)
                .orElseThrow(()->new UsernameNotFoundException("Invalid credentials"));
    }
}
