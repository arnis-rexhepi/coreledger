package dev.coreledger.ledger.security;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.user.User;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Creates short-lived, signed access tokens (JWT). */
@Service
public class TokenService {

    static final String CLAIM_EMAIL = "email";
    static final String CLAIM_NAME = "name";
    static final String CLAIM_ROLES = "roles";
    // The sign-in session this token belongs to, so a user can tell "this device" apart from others.
    static final String CLAIM_SESSION = "sid";

    private final JwtEncoder encoder;
    private final JwtKeys keys;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, JwtKeys keys, CoreLedgerProperties properties, Clock clock) {
        this.encoder = encoder;
        this.keys = keys;
        this.properties = properties;
        this.clock = clock;
    }

    /** A signed access token for this user and sign-in session, plus when it expires. */
    public AccessToken issueAccessToken(User user, UUID sessionId) {
        Instant now = clock.instant();
        // Staff tokens are short-lived, so a stolen one is useless soon and idle sessions end quickly.
        Instant expiresAt = now.plus(
                user.isStaff()
                        ? properties.security().staffAccessTokenTtl()
                        : properties.security().accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.security().issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_NAME, user.getFullName())
                .claim(CLAIM_ROLES, List.of(user.getRole().name()))
                .claim(CLAIM_SESSION, sessionId.toString())
                .build();
        JwsHeader header =
                JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.keyId()).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, expiresAt);
    }

    /** An access token and its expiry time. */
    public record AccessToken(String value, Instant expiresAt) {}
}
