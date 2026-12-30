package dev.coreledger.ledger.security;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.user.Role;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Gives services access to the signed-in user without passing it through every method. */
@Component
public class CurrentUser {

    /** The signed-in user, or a 401 error if the request is anonymous. */
    public AuthenticatedUser require() {
        return find().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Please sign in"));
    }

    /** The signed-in user, or empty for anonymous requests and background jobs. */
    public Optional<AuthenticatedUser> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            Jwt jwt = token.getToken();
            return Optional.of(new AuthenticatedUser(
                    UUID.fromString(jwt.getSubject()),
                    jwt.getClaimAsString(TokenService.CLAIM_EMAIL),
                    Role.valueOf(
                            jwt.getClaimAsStringList(TokenService.CLAIM_ROLES).getFirst())));
        }
        return Optional.empty();
    }

    /** The sign-in session of the current request, if the token carries one. */
    public Optional<UUID> sessionId() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            String sid = token.getToken().getClaimAsString(TokenService.CLAIM_SESSION);
            return Optional.ofNullable(sid).map(UUID::fromString);
        }
        return Optional.empty();
    }
}
