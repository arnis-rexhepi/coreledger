package dev.coreledger.ledger.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import dev.coreledger.ledger.user.Role;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Separate sign-in for staff, two-factor codes, staff roles and a user's own session settings. */
@IntegrationTest
@AutoConfigureMockMvc
class StaffAndTwoFactorIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    Fixtures fixtures;

    @Autowired
    BankClock clock;

    @Test
    void staffMustAddAnAuthenticatorOnTheirFirstSignIn() throws Exception {
        var staff = fixtures.user("Riley Morgan", Role.OPERATOR);

        JsonNode first = SignIn.read(
                json, SignIn.staffLogin(mvc, staff.email(), Fixtures.PASSWORD).andExpect(status().isOk()));
        assertThat(first.get("step").asString()).isEqualTo("TWO_FACTOR_SETUP_REQUIRED");
        assertThat(first.get("tokens").isNull()).isTrue();
        String secret = first.get("challenge").get("secret").asString();
        assertThat(first.get("challenge").get("otpauthUri").asString())
                .startsWith("otpauth://totp/CoreLedger:")
                .contains("secret=" + secret);

        SignIn.twoFactor(
                        mvc,
                        first.get("challenge").get("challengeToken").asString(),
                        SignIn.codeAt(secret, clock.instant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("OPERATOR"))
                .andExpect(jsonPath("$.user.twoFactorEnabled").value(true));

        // From now on the password alone only leads to the code step, without showing the secret again.
        JsonNode second = SignIn.read(json, SignIn.staffLogin(mvc, staff.email(), Fixtures.PASSWORD));
        assertThat(second.get("step").asString()).isEqualTo("TWO_FACTOR_REQUIRED");
        assertThat(second.get("challenge").get("secret").isNull()).isTrue();
    }

    @Test
    void eachSignInPageOnlyAcceptsItsOwnKindOfUser() throws Exception {
        var staff = fixtures.admin();
        var customer = fixtures.customer("Ana Lopez");

        SignIn.customerLogin(mvc, staff.email(), Fixtures.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        SignIn.staffLogin(mvc, customer.email(), Fixtures.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void aCodeWorksOnlyOnceAndWrongCodesRunOut() throws Exception {
        var staff = fixtures.admin();
        Instant now = clock.instant();
        String secret = SignIn.firstStaffSignIn(mvc, json, staff.email(), now).secret();

        // The setup code was just used, so the same code can't sign in again (someone may have seen it).
        String challenge = challengeToken(SignIn.staffLogin(mvc, staff.email(), Fixtures.PASSWORD));
        SignIn.twoFactor(mvc, challenge, SignIn.codeAt(secret, now))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TWO_FACTOR_CODE"));

        // A challenge allows five tries in total; after that even the right code is refused.
        for (int i = 0; i < 4; i++) {
            SignIn.twoFactor(mvc, challenge, "000000").andExpect(status().isUnauthorized());
        }
        Instant later = now.plus(Duration.ofSeconds(60));
        int status = clock.runAt(later, () -> statusOf(challenge, SignIn.codeAt(secret, later)));
        assertThat(status).isEqualTo(401);
    }

    @Test
    void operatorsReviewButOnlyAdminsChangeAccounts() throws Exception {
        var customer = fixtures.customer("Ana Lopez");
        var account = fixtures.account(customer, "EUR");
        String operator = SignIn.firstStaffSignIn(
                        mvc, json, fixtures.user("Riley Morgan", Role.OPERATOR).email(), clock.instant())
                .bearer();
        String admin = SignIn.firstStaffSignIn(mvc, json, fixtures.admin().email(), clock.instant())
                .bearer();
        String freeze = "/api/v1/admin/accounts/" + account.id() + "/freeze";
        String body = "{\"reason\":\"Suspicious sign-ins\"}";

        mvc.perform(get("/api/v1/admin/reviews").header("Authorization", operator))
                .andExpect(status().isOk());
        mvc.perform(post(freeze)
                        .header("Authorization", operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post(freeze)
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"));
    }

    @Test
    void staffSessionsEndAfterFifteenIdleMinutes() throws Exception {
        Instant start = clock.instant();
        var session = SignIn.firstStaffSignIn(mvc, json, fixtures.admin().email(), start);

        assertThat(refreshStatusAt(start.plus(Duration.ofMinutes(16)), session.refreshToken()))
                .isEqualTo(401);

        var active = SignIn.firstStaffSignIn(mvc, json, fixtures.admin().email(), start);
        assertThat(refreshStatusAt(start.plus(Duration.ofMinutes(10)), active.refreshToken()))
                .isEqualTo(200);
    }

    @Test
    void customersCanTurnOnTwoFactorAndThenNeedTheCode() throws Exception {
        var customer = fixtures.customer("Ana Lopez");
        String bearer =
                "Bearer " + customerTokens(customer.email()).get("accessToken").asString();

        JsonNode setup = SignIn.read(
                json,
                mvc.perform(post("/api/v1/me/two-factor/setup").header("Authorization", bearer))
                        .andExpect(status().isOk()));
        String secret = setup.get("secret").asString();

        mvc.perform(post("/api/v1/me/two-factor/enable")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/me/two-factor/enable")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"%s\"}".formatted(SignIn.codeAt(secret, clock.instant()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorEnabled").value(true));

        Instant later = clock.instant().plus(Duration.ofSeconds(90));
        String step = clock.runAt(later, () -> {
            try {
                JsonNode result = SignIn.read(json, SignIn.customerLogin(mvc, customer.email(), Fixtures.PASSWORD));
                String challenge = result.get("challenge").get("challengeToken").asString();
                SignIn.twoFactor(mvc, challenge, SignIn.codeAt(secret, later)).andExpect(status().isOk());
                return result.get("step").asString();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(step).isEqualTo("TWO_FACTOR_REQUIRED");
    }

    @Test
    void usersSeeTheirSessionsAndCanSignOutTheOthers() throws Exception {
        var customer = fixtures.customer("Ana Lopez");
        JsonNode laptop = customerTokens(customer.email());
        JsonNode phone = customerTokens(customer.email());
        String bearer = "Bearer " + laptop.get("accessToken").asString();

        JsonNode sessions = SignIn.read(
                json,
                mvc.perform(get("/api/v1/me/sessions").header("Authorization", bearer))
                        .andExpect(status().isOk()));
        assertThat(sessions).hasSize(2);
        assertThat(sessions.valueStream()
                        .filter(session -> session.get("current").asBoolean()))
                .hasSize(1);

        mvc.perform(post("/api/v1/me/sessions/sign-out-others").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").value(1));
        refresh(phone.get("refreshToken").asString()).andExpect(status().isUnauthorized());
        refresh(laptop.get("refreshToken").asString()).andExpect(status().isOk());
    }

    @Test
    void changingThePasswordSignsOutOtherDevices() throws Exception {
        var customer = fixtures.customer("Ana Lopez");
        JsonNode laptop = customerTokens(customer.email());
        JsonNode phone = customerTokens(customer.email());
        String bearer = "Bearer " + laptop.get("accessToken").asString();

        mvc.perform(put("/api/v1/me/password")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-one-123\",\"newPassword\":\"a-brand-new-secret\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(put("/api/v1/me/password")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"%s\",\"newPassword\":\"a-brand-new-secret\"}"
                                .formatted(Fixtures.PASSWORD)))
                .andExpect(status().isOk());

        refresh(phone.get("refreshToken").asString()).andExpect(status().isUnauthorized());
        SignIn.customerLogin(mvc, customer.email(), "a-brand-new-secret").andExpect(status().isOk());
    }

    @Test
    void aUserCanOnlyEndTheirOwnSessions() throws Exception {
        var ana = fixtures.customer("Ana Lopez");
        var ben = fixtures.customer("Ben Carter");
        String anaBearer =
                "Bearer " + customerTokens(ana.email()).get("accessToken").asString();
        String benBearer =
                "Bearer " + customerTokens(ben.email()).get("accessToken").asString();
        String benSession = SignIn.read(
                        json, mvc.perform(get("/api/v1/me/sessions").header("Authorization", benBearer)))
                .get(0)
                .get("id")
                .asString();

        mvc.perform(delete("/api/v1/me/sessions/" + benSession).header("Authorization", anaBearer))
                .andExpect(status().isNotFound());
    }

    private JsonNode customerTokens(String email) throws Exception {
        JsonNode result = SignIn.read(
                json, SignIn.customerLogin(mvc, email, Fixtures.PASSWORD).andExpect(status().isOk()));
        assertThat(result.get("step").asString()).isEqualTo("AUTHENTICATED");
        return result.get("tokens");
    }

    private String challengeToken(org.springframework.test.web.servlet.ResultActions login) throws Exception {
        return SignIn.read(json, login).get("challenge").get("challengeToken").asString();
    }

    private int statusOf(String challenge, String code) {
        try {
            return SignIn.twoFactor(mvc, challenge, code)
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(token)));
    }

    private int refreshStatusAt(Instant moment, String token) {
        return clock.runAt(moment, () -> {
            try {
                return refresh(token).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }
}
