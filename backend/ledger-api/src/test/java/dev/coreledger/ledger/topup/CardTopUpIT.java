package dev.coreledger.ledger.topup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Card top-ups end to end through the HTTP API, with a fake Stripe so no network is needed. */
@IntegrationTest
@AutoConfigureMockMvc
class CardTopUpIT {

    @TestConfiguration
    static class FakeStripe {
        @Bean
        @Primary
        FakeCardPayments fakeCardPayments() {
            return new FakeCardPayments();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    LedgerAssertions ledger;

    @Autowired
    FakeCardPayments stripe;

    @Test
    void optionsTellTheWebAppTopUpsAreOnAndTheirLimits() throws Exception {
        Customer ana = register("Ana Options");

        mvc.perform(get("/api/v1/top-ups/options").header("Authorization", ana.bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.testMode").value(true))
                .andExpect(jsonPath("$.minAmount").value("1.00"))
                .andExpect(jsonPath("$.maxAmount").value("1000.00"));
    }

    @Test
    void aPaidTopUpAddsTheMoneyExactlyOnce() throws Exception {
        Customer ana = register("Ana Card");
        String page = startTopUp(ana, "50.00");
        stripe.pay(page);

        confirm(ana, page)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        // Reloading the return page, and Stripe's own callback, must not add the money again.
        confirm(ana, page)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        callback("completed:" + page, FakeCardPayments.VALID_SIGNATURE).andExpect(status().isOk());

        assertThat(balanceOf(ana)).isEqualTo("1050.00");
        mvc.perform(get("/api/v1/accounts/" + ana.accountId + "/activity").header("Authorization", ana.bearer))
                .andExpect(jsonPath("$.items[0].description").value("Card top-up"))
                .andExpect(jsonPath("$.items[0].counterparty.label").value("Card"))
                .andExpect(jsonPath("$.items[0].amount.amount").value("50.00"));
        ledger.assertBooksBalance(ana.accountId);
    }

    @Test
    void comingBackWithoutPayingAddsNothing() throws Exception {
        Customer ana = register("Ana Unpaid");
        String page = startTopUp(ana, "20.00");

        confirm(ana, page)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThat(balanceOf(ana)).isEqualTo("1000.00");
    }

    @Test
    void stripesCallbackAddsTheMoneyEvenIfTheCustomerNeverCameBack() throws Exception {
        Customer ana = register("Ana Callback");
        String page = startTopUp(ana, "75.00");
        stripe.pay(page);

        callback("completed:" + page, FakeCardPayments.VALID_SIGNATURE).andExpect(status().isOk());

        assertThat(balanceOf(ana)).isEqualTo("1075.00");
    }

    @Test
    void theReturnAndTheCallbackArrivingTogetherStillAddTheMoneyOnce() throws Exception {
        Customer ana = register("Ana Race");
        String page = startTopUp(ana, "40.00");
        stripe.pay(page);

        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            attempts.add(() -> {
                start.await();
                return confirm(ana, page).andReturn().getResponse().getStatus();
            });
            attempts.add(() -> {
                start.await();
                return callback("completed:" + page, FakeCardPayments.VALID_SIGNATURE)
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });
        }
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(attempts.size())) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> attempt : attempts) {
                futures.add(pool.submit(attempt));
            }
            start.countDown();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
        }

        assertThat(statuses).containsOnly(200);
        assertThat(balanceOf(ana)).isEqualTo("1040.00");
        ledger.assertBooksBalance(ana.accountId);
    }

    @Test
    void aPaymentForADifferentAmountIsNeverCredited() throws Exception {
        Customer ana = register("Ana Tampered");
        String page = startTopUp(ana, "10.00");
        stripe.payDifferentAmount(page, 1_000_00);

        confirm(ana, page)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        assertThat(balanceOf(ana)).isEqualTo("1000.00");
    }

    @Test
    void amountsOutsideTheLimitsAreRefused() throws Exception {
        Customer ana = register("Ana Limits");

        start(ana, ana.accountId, "1000.01").andExpect(status().isBadRequest());
        start(ana, ana.accountId, "0.50").andExpect(status().isBadRequest());
    }

    @Test
    void customersCanOnlyTopUpAndConfirmTheirOwnAccounts() throws Exception {
        Customer ana = register("Ana Owner");
        Customer ben = register("Ben Stranger");

        start(ben, ana.accountId, "10.00").andExpect(status().isNotFound());

        String page = startTopUp(ana, "10.00");
        stripe.pay(page);
        confirm(ben, page).andExpect(status().isNotFound());

        assertThat(balanceOf(ben)).isEqualTo("1000.00");
        assertThat(balanceOf(ana)).isEqualTo("1000.00");
    }

    @Test
    void callbacksWithoutAValidSignatureAreRefused() throws Exception {
        Customer ana = register("Ana Forged");
        String page = startTopUp(ana, "30.00");
        stripe.pay(page);

        callback("completed:" + page, "forged").andExpect(status().isBadRequest());
        // A signed callback about a payment this bank never started is accepted and ignored.
        callback("completed:cs_test_unknown", FakeCardPayments.VALID_SIGNATURE).andExpect(status().isOk());

        assertThat(balanceOf(ana)).isEqualTo("1000.00");
    }

    private String startTopUp(Customer customer, String amount) throws Exception {
        String url = read(start(customer, customer.accountId, amount).andExpect(status().isCreated()))
                .get("checkoutUrl")
                .asString();
        return FakeCardPayments.idFrom(url);
    }

    private ResultActions start(Customer customer, UUID accountId, String amount) throws Exception {
        return mvc.perform(post("/api/v1/top-ups")
                .header("Authorization", customer.bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"%s\",\"amount\":\"%s\"}".formatted(accountId, amount)));
    }

    private ResultActions confirm(Customer customer, String page) throws Exception {
        return mvc.perform(post("/api/v1/top-ups/confirm")
                .header("Authorization", customer.bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\"}".formatted(page)));
    }

    private ResultActions callback(String payload, String signature) throws Exception {
        return mvc.perform(post("/api/v1/webhooks/stripe")
                .header("Stripe-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload));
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
        return new Customer(bearer, UUID.fromString(account.get("id").asString()));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private record Customer(String bearer, UUID accountId) {}

    private String balanceOf(Customer customer) throws Exception {
        return read(mvc.perform(get("/api/v1/accounts/" + customer.accountId).header("Authorization", customer.bearer)))
                .get("balance")
                .get("amount")
                .asString();
    }
}
