package Internship.Management.System.account.registration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;

/** Shared SD01/SD02 link construction; only the digest is persisted. */
@Component
public class VerificationLinkIssuer {
    private final Clock clock;
    private final SecureRandom random;
    private final String verificationUrl;
    public VerificationLinkIssuer(Clock clock, SecureRandom random,
            @Value("${ims.registration.verification-url:}") String verificationUrl) {
        this.clock=clock; this.random=random; this.verificationUrl=verificationUrl;
    }
    public VerificationToken issue(PendingRegistration registration) {
        URI endpoint=URI.create(verificationUrl);
        if (!endpoint.isAbsolute() || !("https".equals(endpoint.getScheme()) || "http".equals(endpoint.getScheme()))
                || endpoint.getHost()==null || endpoint.getRawQuery()!=null || endpoint.getFragment()!=null || endpoint.getUserInfo()!=null)
            throw new IllegalStateException("Configure an absolute HTTP(S) ims.registration.verification-url without query or fragment");
        byte[] bytes=new byte[32]; random.nextBytes(bytes);
        String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        VerificationToken token=new VerificationToken(RegistrationControl.digest(raw),registration,clock);
        token.setVerificationLink(UriComponentsBuilder.fromUri(endpoint).queryParam("token",raw).build().toUriString());
        return token;
    }
}
