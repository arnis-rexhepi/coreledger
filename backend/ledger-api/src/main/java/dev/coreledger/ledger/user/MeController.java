package dev.coreledger.ledger.user;

import dev.coreledger.ledger.auth.AccountSettingsService;
import dev.coreledger.ledger.auth.SettingsDtos;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own profile and security settings. */
@Tag(name = "Profile")
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserRepository users;
    private final CurrentUser currentUser;
    private final AccountSettingsService settings;

    public MeController(UserRepository users, CurrentUser currentUser, AccountSettingsService settings) {
        this.users = users;
        this.currentUser = currentUser;
        this.settings = settings;
    }

    /** Returns the signed-in user's profile. */
    @Operation(summary = "My profile")
    @GetMapping
    public UserDto me() {
        return users.findById(currentUser.require().id())
                .map(UserDto::of)
                .orElseThrow(() -> ApiException.notFound("User"));
    }

    /** Changes the display name. */
    @Operation(summary = "Update my profile")
    @PatchMapping
    public UserDto updateProfile(@Valid @RequestBody SettingsDtos.UpdateProfile request) {
        return settings.updateProfile(currentUser.require(), request);
    }

    /** Changes the password; every other session is signed out. */
    @Operation(summary = "Change my password")
    @PutMapping("/password")
    public SettingsDtos.SignedOut changePassword(@Valid @RequestBody SettingsDtos.ChangePassword request) {
        return settings.changePassword(currentUser.require(), currentSession(), request);
    }

    /** Lists the places where this user is signed in. */
    @Operation(summary = "Where I'm signed in")
    @GetMapping("/sessions")
    public List<SettingsDtos.Session> sessions() {
        return settings.sessions(currentUser.require(), currentSession());
    }

    /** Signs out one session, for example a lost phone. */
    @Operation(summary = "Sign out one session")
    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSession(@PathVariable UUID id) {
        settings.revokeSession(currentUser.require(), id);
    }

    /** Signs out everywhere except the current browser. */
    @Operation(summary = "Sign out all other sessions")
    @PostMapping("/sessions/sign-out-others")
    public SettingsDtos.SignedOut signOutOthers() {
        return settings.revokeOtherSessions(currentUser.require(), currentSession());
    }

    /** Starts setting up an authenticator app and returns its secret. */
    @Operation(summary = "Start setting up two-factor sign-in")
    @PostMapping("/two-factor/setup")
    public SettingsDtos.TwoFactorSetup startTwoFactor() {
        return settings.startTwoFactorSetup(currentUser.require());
    }

    /** Confirms the authenticator app with its first code, which turns two-factor sign-in on. */
    @Operation(summary = "Turn on two-factor sign-in")
    @PostMapping("/two-factor/enable")
    public UserDto enableTwoFactor(@Valid @RequestBody SettingsDtos.TwoFactorCode request) {
        return settings.confirmTwoFactor(currentUser.require(), request);
    }

    /** Turns two-factor sign-in off (customers only). */
    @Operation(summary = "Turn off two-factor sign-in")
    @PostMapping("/two-factor/disable")
    public UserDto disableTwoFactor(@Valid @RequestBody SettingsDtos.DisableTwoFactor request) {
        return settings.disableTwoFactor(currentUser.require(), request);
    }

    // Tokens from before sessions were tracked have no session id; a random one matches nothing.
    private UUID currentSession() {
        return currentUser.sessionId().orElseGet(UUID::randomUUID);
    }
}
