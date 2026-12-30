package dev.coreledger.ledger.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.coreledger.ledger.auth.twofactor.Totp;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Sign-in steps over HTTP, shared by the API tests. */
public final class SignIn {

    private SignIn() {}

    public static ResultActions customerLogin(MockMvc mvc, String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    public static ResultActions staffLogin(MockMvc mvc, String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/staff/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    public static ResultActions twoFactor(MockMvc mvc, String challengeToken, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/two-factor")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"challengeToken\":\"%s\",\"code\":\"%s\"}".formatted(challengeToken, code)));
    }

    /** The code an authenticator app would show for this secret at this moment. */
    public static String codeAt(String secret, Instant moment) {
        return Totp.codeFor(secret, Totp.stepAt(moment));
    }

    /**
     * Signs in a staff member for the first time: password, then the setup code. Returns the token
     * response and the authenticator secret, which the test needs for later sign-ins.
     */
    public static StaffSession firstStaffSignIn(MockMvc mvc, JsonMapper json, String email, Instant now)
            throws Exception {
        JsonNode challenge =
                read(json, staffLogin(mvc, email, Fixtures.PASSWORD)).get("challenge");
        String secret = challenge.get("secret").asString();
        JsonNode tokens =
                read(json, twoFactor(mvc, challenge.get("challengeToken").asString(), codeAt(secret, now)));
        return new StaffSession(
                secret,
                tokens.get("accessToken").asString(),
                tokens.get("refreshToken").asString());
    }

    public static JsonNode read(JsonMapper json, ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** A signed-in staff member and their authenticator secret. */
    public record StaffSession(String secret, String accessToken, String refreshToken) {
        public String bearer() {
            return "Bearer " + accessToken;
        }
    }
}
