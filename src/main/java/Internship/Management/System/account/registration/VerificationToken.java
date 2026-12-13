package Internship.Management.System.account.registration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.persistence.Transient;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * A single-use email link, stored as a digest rather than a bearer token.
 * The issuing control must generate a secure token and hash it before construction.
 * UTC Instant timestamps and the digest primary key are persistence choices.
 */
@Entity
@Table(name = "verification_tokens")
public class VerificationToken {

    public static final int VERIFICATION_DURATION = 24;

    @Id
    @Column(nullable = false, updatable = false)
    private String tokenDigest;

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registration_email", nullable = false, updatable = false)
    private PendingRegistration pendingRegistration;

    @Version
    @Column(name = "version")
    private Long version;

    // Only the issuing SD01 transaction needs the bearer URL; never persisted.
    @Transient
    private String verificationLink;

    public String getVerificationLink() { return verificationLink; }
    void setVerificationLink(String link) { verificationLink = link; }

    protected VerificationToken() {
        // Required by JPA.
    }

    public VerificationToken(String tokenDigest, PendingRegistration registration) {
        this(tokenDigest, registration, Clock.systemUTC());
    }

    public VerificationToken(String tokenDigest, PendingRegistration registration, Clock clock) {
        this.tokenDigest = Objects.requireNonNull(tokenDigest, "Token digest is required");
        if (tokenDigest.isBlank()) {
            throw new IllegalArgumentException("Token digest must not be blank");
        }
        this.pendingRegistration = Objects.requireNonNull(registration, "Pending registration is required");
        this.expiresAt = Objects.requireNonNull(clock, "Clock is required").instant()
                .plus(VERIFICATION_DURATION, ChronoUnit.HOURS);
        registration.addVerificationToken(this);
    }

    public String getTokenDigest() {
        return tokenDigest;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public PendingRegistration getPendingRegistration() {
        return pendingRegistration;
    }

    public TokenValidity checkValidity() {
        return checkValidity(Clock.systemUTC());
    }

    /** Expiry is exclusive: a link is expired at its exact expiry instant. */
    public TokenValidity checkValidity(Clock clock) {
        Objects.requireNonNull(clock, "Clock is required");
        if (tokenDigest == null || tokenDigest.isBlank() || expiresAt == null || pendingRegistration == null) {
            return TokenValidity.INVALID;
        }
        if (consumedAt != null) {
            return TokenValidity.USED;
        }
        return clock.instant().isBefore(expiresAt) ? TokenValidity.VALID : TokenValidity.EXPIRED;
    }

    public void invalidate() {
        invalidate(Clock.systemUTC());
    }

    /** Used for successful consumption and resend; preserves the first invalidation time. */
    public void invalidate(Clock clock) {
        Objects.requireNonNull(clock, "Clock is required");
        if (consumedAt == null) {
            consumedAt = clock.instant();
        }
    }
}
