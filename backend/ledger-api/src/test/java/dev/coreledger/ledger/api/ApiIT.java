package dev.coreledger.ledger.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The HTTP API end to end: sign-up, security rules, error format and idempotent money requests. */
@IntegrationTest
@AutoConfigureMockMvc
class ApiIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    Fixtures fixtures;

    @Autowired
    BankClock clock;

    @Test
    void signUpOpensAFirstAccountWithWelcomeMoneyAndReturnsTokens() throws Exception {
        Session ana = register("Ana Lopez", "EUR");

        mvc.perform(get("/api/v1/accounts").header("Authorization", ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].currency").value("EUR"))
                .andExpect(jsonPath("$[0].balance.amount").value("1000.00"));
    }

    @Test
    void requestsWithoutATokenGet401InProblemFormat() throws Exception {
        mvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void customersCannotReachStaffEndpoints() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        mvc.perform(get("/api/v1/admin/overview").header("Authorization", ana.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void customersCannotSeeEachOthersAccounts() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        Session ben = register("Ben Carter", "EUR");
        String benAccount = firstAccount(ben).get("id").asString();

        mvc.perform(get("/api/v1/accounts/" + benAccount).header("Authorization", ana.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/accounts/" + benAccount + "/activity").header("Authorization", ana.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void moneyRequestsNeedAnIdempotencyKeyAndReplaySafely() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        String accountId = firstAccount(ana).get("id").asString();
        String body = "{\"accountId\":\"%s\",\"amount\":\"75.00\",\"description\":\"Cash\"}".formatted(accountId);

        mvc.perform(post("/api/v1/deposits")
                        .header("Authorization", ana.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_MISSING"));

        String key = "deposit-" + UUID.randomUUID();
        MvcResult first = mvc.perform(post("/api/v1/deposits")
                        .header("Authorization", ana.bearer())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult second = mvc.perform(post("/api/v1/deposits")
                        .header("Authorization", ana.bearer())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn();

        assertThat(read(first).get("id")).isEqualTo(read(second).get("id"));
        assertThat(firstAccount(ana).get("balance").get("amount").asString()).isEqualTo("1075.00");
    }

    @Test
    void accountPagesShowHistoryActivityAndRecipientLookup() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        JsonNode account = firstAccount(ana);
        String accountId = account.get("id").asString();
        mvc.perform(post("/api/v1/deposits")
                        .header("Authorization", ana.bearer())
                        .header("Idempotency-Key", "deposit-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"%s\",\"amount\":\"120.40\"}".formatted(accountId)))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/accounts/" + accountId + "/balance-history?days=7")
                        .header("Authorization", ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[6].balance.amount").value("1120.40"));
        mvc.perform(get("/api/v1/accounts/" + accountId + "/activity").header("Authorization", ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].amount.amount").value("120.40"))
                .andExpect(jsonPath("$.items[0].balanceAfter.amount").value("1120.40"));

        Session ben = register("Ben Carter", "EUR");
        mvc.perform(get("/api/v1/accounts/lookup")
                        .param("number", account.get("accountNumber").asString())
                        .header("Authorization", ben.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holderName").value("Ana L."))
                .andExpect(jsonPath("$.canReceive").value(true));
    }

    @Test
    void transfersShowTheOtherPersonsNameButNotTheirAccountNickname() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        Session ben = register("Ben Carter", "EUR");
        String anaAccount = firstAccount(ana).get("id").asString();
        String benNumber = firstAccount(ben).get("accountNumber").asString();
        mvc.perform(post("/api/v1/deposits")
                        .header("Authorization", ana.bearer())
                        .header("Idempotency-Key", "deposit-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"%s\",\"amount\":\"50.00\"}".formatted(anaAccount)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/transfers")
                        .header("Authorization", ana.bearer())
                        .header("Idempotency-Key", "transfer-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceAccountId\":\"%s\",\"destinationAccountNumber\":\"%s\",\"amount\":\"20.00\"}"
                                .formatted(anaAccount, benNumber)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.destination.holderName").value("Ben Carter"))
                .andExpect(jsonPath("$.destination.label").isEmpty())
                .andExpect(jsonPath("$.source.label").isEmpty());
    }

    @Test
    void validationErrorsListTheBadFields() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));
    }

    @Test
    void repeatedWrongPasswordsLockTheLogin() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        for (int i = 0; i < 5; i++) {
            login(ana.email(), "wrong-password-123").andExpect(status().isUnauthorized());
        }
        login(ana.email(), Fixtures.PASSWORD)
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("LOGIN_LOCKED"));
    }

    @Test
    void unknownEmailAndWrongPasswordLookTheSame() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        String wrongPassword = login(ana.email(), "wrong-password-123")
                .andReturn()
                .getResponse()
                .getContentAsString();
        String unknownEmail = login("nobody-" + UUID.randomUUID() + "@example.com", "wrong-password-123")
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(wrongPassword).get("detail"))
                .isEqualTo(json.readTree(unknownEmail).get("detail"));
    }

    @Test
    void parallelRefreshesFromOneBrowserBothSucceed() throws Exception {
        Session ana = register("Ana Lopez", "EUR");

        refresh(ana.refreshToken()).andExpect(status().isOk());
        refresh(ana.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void reusingAnOldRefreshTokenRevokesTheWholeSession() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        JsonNode rotated =
                read(refresh(ana.refreshToken()).andExpect(status().isOk()).andReturn());

        // A minute later the old token shows up again: that's no longer a race, it's a stolen copy.
        Instant later = clock.instant().plus(Duration.ofMinutes(1));
        assertThat(refreshStatusAt(later, ana.refreshToken())).isEqualTo(401);
        // The thief's attempt also signs out the real user's newer token.
        assertThat(refreshStatusAt(later, rotated.get("refreshToken").asString()))
                .isEqualTo(401);
    }

    @Test
    void signingOutEndsTheSession() throws Exception {
        Session ana = register("Ana Lopez", "EUR");
        mvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(ana.refreshToken())))
                .andExpect(status().is2xxSuccessful());
        refresh(ana.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void staffCanSeeTheOverviewAndAuditLog() throws Exception {
        var staff = fixtures.admin();
        String token = SignIn.firstStaffSignIn(mvc, json, staff.email(), clock.instant())
                .accessToken();

        mvc.perform(get("/api/v1/admin/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customers").isNumber());
        mvc.perform(get("/api/v1/admin/audit-log?action=LOGIN_SUCCEEDED").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("LOGIN_SUCCEEDED"));
    }

    @Test
    void openApiDocsArePublic() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("CoreLedger API"));
    }

    private Session register(String name, String currency) throws Exception {
        String email = name.toLowerCase().replace(' ', '.') + "+" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"fullName\":\"%s\",\"currency\":\"%s\"}"
                                .formatted(email, Fixtures.PASSWORD, name, currency)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = read(result);
        return new Session(
                email,
                body.get("accessToken").asString(),
                body.get("refreshToken").asString());
    }

    private ResultActions login(String email, String password) throws Exception {
        return SignIn.customerLogin(mvc, email, password);
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)));
    }

    private JsonNode firstAccount(Session session) throws Exception {
        return read(mvc.perform(get("/api/v1/accounts").header("Authorization", session.bearer()))
                        .andReturn())
                .get(0);
    }

    private int refreshStatusAt(Instant moment, String refreshToken) {
        return clock.runAt(moment, () -> {
            try {
                return refresh(refreshToken).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private record Session(String email, String accessToken, String refreshToken) {
        String bearer() {
            return "Bearer " + accessToken;
        }
    }
}
