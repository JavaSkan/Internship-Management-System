package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountContext;
import Internship.Management.System.account.User;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Credential snapshot, not a managed entity. No application authorities are assigned. */
public final class AccountPrincipal implements UserDetails, CredentialsContainer {
    private final UUID userId;
    private final String email;
    private final AccountContext context;
    private String passwordHash;
    public AccountPrincipal(User account) {
        userId=account.getUserId(); email=account.getEmail();
        context=account.getAccountContext(); passwordHash=account.getPasswordHash();
    }
    public UUID getUserId() { return userId; }
    public AccountContext getAccountContext() { return context; }
    @Override public String getUsername() { return email; }
    @Override public String getPassword() { return passwordHash; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return List.of(); }
    // Institutional pending/rejected users can later log in with restricted access.
    @Override public boolean isEnabled() { return context.emailVerified(); }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public void eraseCredentials() { passwordHash=null; }
    @Override public String toString() { return "AccountPrincipal[personal data and credentials redacted]"; }
}
