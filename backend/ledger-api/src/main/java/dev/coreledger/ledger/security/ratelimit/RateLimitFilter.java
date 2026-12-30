package dev.coreledger.ledger.security.ratelimit;

import dev.coreledger.ledger.common.web.ClientInfo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Slows down clients that send too many requests: password guessing, mass sign-ups and payment
 * floods get a 429 answer with a Retry-After header. Runs after the access token is checked, so
 * signed-in users are counted per user rather than per IP address.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    // Each limit is per client. Sign-in also has a per-account lockout after 5 wrong passwords.
    static final RateLimitRule SIGN_IN =
            new RateLimitRule("sign-in", 10, Duration.ofMinutes(1), RateLimitRule.KeyBy.IP);
    static final RateLimitRule SIGN_UP = new RateLimitRule("sign-up", 5, Duration.ofHours(1), RateLimitRule.KeyBy.IP);
    static final RateLimitRule REFRESH =
            new RateLimitRule("refresh", 60, Duration.ofMinutes(1), RateLimitRule.KeyBy.IP);
    static final RateLimitRule MONEY = new RateLimitRule("money", 30, Duration.ofMinutes(1), RateLimitRule.KeyBy.USER);
    static final RateLimitRule GENERAL = new RateLimitRule("api", 300, Duration.ofMinutes(1), RateLimitRule.KeyBy.USER);

    private static final Set<String> SIGN_IN_PATHS =
            Set.of("/api/v1/auth/login", "/api/v1/auth/staff/login", "/api/v1/auth/two-factor");
    private static final List<String> MONEY_PATHS = List.of(
            "/api/v1/deposits",
            "/api/v1/top-ups",
            "/api/v1/withdrawals",
            "/api/v1/transfers",
            "/api/v1/exchanges",
            "/api/v1/scheduled-transfers",
            "/api/v1/payment-requests");

    private final RateLimiter limiter;
    private final Clock clock;

    public RateLimitFilter(RateLimiter limiter, Clock clock) {
        this.limiter = limiter;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimitRule rule = ruleFor(request);
        Duration wait = limiter.tryAcquire(keyFor(rule), rule, clock.instant());
        if (!wait.isZero()) {
            reject(response, wait);
            return;
        }
        chain.doFilter(request, response);
    }

    static RateLimitRule ruleFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!"POST".equals(request.getMethod())) {
            return GENERAL;
        }
        if (SIGN_IN_PATHS.contains(path)) {
            return SIGN_IN;
        }
        if (path.equals("/api/v1/auth/register")) {
            return SIGN_UP;
        }
        if (path.equals("/api/v1/auth/refresh")) {
            return REFRESH;
        }
        if (MONEY_PATHS.stream().anyMatch(path::startsWith)) {
            return MONEY;
        }
        return GENERAL;
    }

    private static String keyFor(RateLimitRule rule) {
        String ip = Optional.ofNullable(ClientInfo.ip()).orElse("unknown");
        if (rule.keyBy() == RateLimitRule.KeyBy.USER) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken token) {
                return "user:" + token.getToken().getSubject();
            }
        }
        return "ip:" + ip;
    }

    private static void reject(HttpServletResponse response, Duration wait) throws IOException {
        long seconds = Math.max(1, (wait.toMillis() + 999) / 1000);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(seconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter()
                .write(("{\"type\":\"https://coreledger.dev/problems/rate-limited\",\"title\":\"Too many requests\","
                                + "\"status\":429,\"detail\":\"Too many requests. Please wait %d seconds and try again.\","
                                + "\"code\":\"RATE_LIMITED\",\"retryAfterSeconds\":%d}")
                        .formatted(seconds, seconds));
    }
}
