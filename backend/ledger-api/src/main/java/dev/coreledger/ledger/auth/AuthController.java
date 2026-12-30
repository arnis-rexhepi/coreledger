package dev.coreledger.ledger.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints for signing up, in and out. Customers and staff sign in at different endpoints. */
@Tag(name = "Authentication")
@SecurityRequirements
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Creates a customer with a first account and returns tokens. */
    @Operation(summary = "Sign up as a new customer")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDtos.TokenResponse register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        return authService.register(request);
    }

    /** Customer sign-in. Returns tokens, or a two-factor challenge if the customer turned it on. */
    @Operation(summary = "Sign in as a customer")
    @PostMapping("/login")
    public AuthDtos.SignInResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.signIn(request, AuthService.Portal.CUSTOMER);
    }

    /** Staff sign-in. Always returns a two-factor challenge (or the setup for a first sign-in). */
    @Operation(summary = "Sign in as bank staff")
    @PostMapping("/staff/login")
    public AuthDtos.SignInResponse staffLogin(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.signIn(request, AuthService.Portal.STAFF);
    }

    /** Answers a two-factor challenge with the code from the authenticator app. */
    @Operation(summary = "Finish signing in with a two-factor code")
    @PostMapping("/two-factor")
    public AuthDtos.TokenResponse twoFactor(@Valid @RequestBody AuthDtos.TwoFactorRequest request) {
        return authService.completeTwoFactor(request);
    }

    /** Exchanges a refresh token for a fresh token pair. */
    @Operation(summary = "Get new tokens with a refresh token")
    @PostMapping("/refresh")
    public AuthDtos.TokenResponse refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /** Revokes the refresh token so it can't be used again. */
    @Operation(summary = "Sign out")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        authService.logout(request.refreshToken());
    }
}
