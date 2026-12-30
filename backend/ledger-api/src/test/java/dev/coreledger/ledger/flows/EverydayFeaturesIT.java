package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.request.PaymentRequest;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Welcome money, saved contacts and "pay me" links, through the HTTP API like the web app uses them. */
@IntegrationTest
@AutoConfigureMockMvc
class EverydayFeaturesIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    LedgerAssertions ledger;

    @Autowired
    BankClock clock;

    @Test
    void newCustomersStartWithBalancedWelcomeMoney() throws Exception {
        Customer ana = register("Ana Welcome");

        assertThat(ana.balance()).isEqualTo("1000.00");
        mvc.perform(get("/api/v1/accounts/" + ana.accountId + "/activity").header("Authorization", ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].description").value("Welcome money"));
        ledger.assertBooksBalance(ana.accountId);
    }

    @Test
    void recentRecipientsCanBeSavedAsContacts() throws Exception {
        Customer ana = register("Ana Contacts");
        Customer ben = register("Ben Carter");
        send(ana, ben, "12.00").andExpect(status().isCreated());

        mvc.perform(get("/api/v1/payees/recent").header("Authorization", ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accountNumber").value(ben.accountNumber))
                .andExpect(jsonPath("$[0].holderName").value("Ben C."));

        String payeeId = read(savePayee(ana, ben.accountNumber, "Ben from football")
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.holderName").value("Ben C.")))
                .get("id")
                .asString();
        mvc.perform(get("/api/v1/payees").header("Authorization", ana.bearer()))
                .andExpect(jsonPath("$[0].nickname").value("Ben from football"));
        // Once saved, Ben moves from "recent" to the contacts list.
        mvc.perform(get("/api/v1/payees/recent").header("Authorization", ana.bearer()))
                .andExpect(jsonPath("$.length()").value(0));

        savePayee(ana, ben.accountNumber, "Again").andExpect(status().isBadRequest());
        savePayee(ana, ana.accountNumber, "Me").andExpect(status().isBadRequest());
        // Someone else's contact looks the same as one that doesn't exist.
        mvc.perform(delete("/api/v1/payees/" + payeeId).header("Authorization", ben.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/payees/" + payeeId).header("Authorization", ana.bearer()))
                .andExpect(status().isNoContent());
    }

    @Test
    void aPaymentRequestIsPaidOnceAndShowsLittleToStrangers() throws Exception {
        Customer ben = register("Ben Requester");
        Customer ana = register("Ana Payer");
        Customer chloe = register("Chloe Late");
        String code = createRequest(ben, "25.50", "Concert tickets");

        // No sign-in needed to see the request, and no account number is shown.
        mvc.perform(get("/api/v1/payment-requests/public/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requesterName").value("Ben R."))
                .andExpect(jsonPath("$.amount.amount").value("25.50"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.accountNumber").doesNotExist());
        mvc.perform(post("/api/v1/payment-requests/public/" + code + "/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceAccountId\":\"%s\"}".formatted(ana.accountId)))
                .andExpect(status().isUnauthorized());

        pay(ben, code).andExpect(status().isBadRequest());
        pay(ana, code)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Concert tickets"));
        // A retry by the same payer gets the same payment back instead of paying twice.
        pay(ana, code).andExpect(status().isOk()).andExpect(header().string("Idempotent-Replayed", "true"));
        pay(chloe, code).andExpect(status().isConflict());

        assertThat(ana.balance()).isEqualTo("974.50");
        assertThat(ben.balance()).isEqualTo("1025.50");
        mvc.perform(get("/api/v1/payment-requests").header("Authorization", ben.bearer()))
                .andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].paidByName").value("Ana P."));
        ledger.assertBooksBalance(ana.accountId, ben.accountId);
    }

    @Test
    void cancelledAndExpiredRequestsCannotBePaid() throws Exception {
        Customer ben = register("Ben Closer");
        Customer ana = register("Ana Closer");
        String cancelled = createRequest(ben, "5.00", null);
        String id = read(mvc.perform(get("/api/v1/payment-requests").header("Authorization", ben.bearer())))
                .get(0)
                .get("id")
                .asString();
        mvc.perform(post("/api/v1/payment-requests/" + id + "/cancel").header("Authorization", ana.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/payment-requests/" + id + "/cancel").header("Authorization", ben.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        pay(ana, cancelled).andExpect(status().isConflict());

        String expiring = createRequest(ben, "5.00", null);
        int afterExpiry =
                clock.runAt(clock.instant().plus(PaymentRequest.LIFETIME).plus(Duration.ofMinutes(1)), () -> {
                    try {
                        return pay(ana, expiring).andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
        assertThat(afterExpiry).isEqualTo(409);
        assertThat(ana.balance()).isEqualTo("1000.00");
    }

    @Test
    void twoPeoplePayingTheSameLinkAtOnceMoveMoneyOnce() throws Exception {
        Customer ben = register("Ben Racer");
        List<Customer> payers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            payers.add(register("Payer Number" + i));
        }
        String code = createRequest(ben, "10.00", "Race");

        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (Customer payer : payers) {
            attempts.add(() -> {
                start.await();
                return pay(payer, code).andReturn().getResponse().getStatus();
            });
        }
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(payers.size())) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> attempt : attempts) {
                futures.add(pool.submit(attempt));
            }
            start.countDown();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
        }

        assertThat(statuses).filteredOn(code201 -> code201 == 201).hasSize(1);
        assertThat(statuses).filteredOn(code409 -> code409 == 409).hasSize(payers.size() - 1);
        assertThat(ben.balance()).isEqualTo("1010.00");
    }

    private Customer register(String name) throws Exception {
        String email = name.toLowerCase().replace(' ', '.') + "+" + UUID.randomUUID() + "@example.com";
        JsonNode tokens = read(mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"fullName\":\"%s\",\"currency\":\"EUR\"}"
                                .formatted(email, Fixtures.PASSWORD, name)))
                .andExpect(status().isCreated()));
        String bearer = "Bearer " + tokens.get("accessToken").asString();
        JsonNode account = read(mvc.perform(get("/api/v1/accounts").header("Authorization", bearer)))
                .get(0);
        return new Customer(
                bearer,
                UUID.fromString(account.get("id").asString()),
                account.get("accountNumber").asString());
    }

    private ResultActions send(Customer from, Customer to, String amount) throws Exception {
        return mvc.perform(post("/api/v1/transfers")
                .header("Authorization", from.bearer())
                .header("Idempotency-Key", Fixtures.key())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sourceAccountId\":\"%s\",\"destinationAccountNumber\":\"%s\",\"amount\":\"%s\"}"
                        .formatted(from.accountId, to.accountNumber, amount)));
    }

    private ResultActions savePayee(Customer owner, String accountNumber, String nickname) throws Exception {
        return mvc.perform(post("/api/v1/payees")
                .header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountNumber\":\"%s\",\"nickname\":\"%s\"}".formatted(accountNumber, nickname)));
    }

    private String createRequest(Customer requester, String amount, String note) throws Exception {
        String noteJson = note == null ? "null" : "\"" + note + "\"";
        return read(mvc.perform(post("/api/v1/payment-requests")
                                .header("Authorization", requester.bearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"accountId\":\"%s\",\"amount\":\"%s\",\"note\":%s}"
                                        .formatted(requester.accountId, amount, noteJson)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("OPEN")))
                .get("code")
                .asString();
    }

    private ResultActions pay(Customer payer, String code) throws Exception {
        return mvc.perform(post("/api/v1/payment-requests/public/" + code + "/pay")
                .header("Authorization", payer.bearer())
                .header("Idempotency-Key", Fixtures.key())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sourceAccountId\":\"%s\"}".formatted(payer.accountId)));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private final class Customer {
        private final String bearer;
        private final UUID accountId;
        private final String accountNumber;

        Customer(String bearer, UUID accountId, String accountNumber) {
            this.bearer = bearer;
            this.accountId = accountId;
            this.accountNumber = accountNumber;
        }

        String bearer() {
            return bearer;
        }

        String balance() throws Exception {
            return read(mvc.perform(get("/api/v1/accounts/" + accountId).header("Authorization", bearer)))
                    .get("balance")
                    .get("amount")
                    .asString();
        }
    }
}
