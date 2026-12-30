package dev.coreledger.ledger.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** PDF receipts and searching an account's activity. */
@IntegrationTest
@AutoConfigureMockMvc
class ReceiptAndSearchIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    Fixtures fixtures;

    @Test
    void theSenderGetsAPdfReceiptButStrangersDont() throws Exception {
        var ana = fixtures.customer("Ana Lopez");
        var ben = fixtures.customer("Ben Carter");
        var chloe = fixtures.customer("Chloe Martin");
        var from = fixtures.fundedAccount(ana, "EUR", "100.00");
        var to = fixtures.account(ben, "EUR");
        var transfer = fixtures.transfer(ana, from, to, "42.50");
        String receipt = "/api/v1/transactions/" + transfer.getId() + "/receipt";

        byte[] pdf = mvc.perform(get(receipt).header("Authorization", bearer(ana.email())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");

        mvc.perform(get(receipt).header("Authorization", bearer(chloe.email()))).andExpect(status().isNotFound());
    }

    @Test
    void activityCanBeFilteredByTextAndDirection() throws Exception {
        var ana = fixtures.customer("Ana Lopez");
        var ben = fixtures.customer("Ben Carter Searchable");
        var main = fixtures.fundedAccount(ana, "EUR", "100.00");
        var bens = fixtures.account(ben, "EUR");
        fixtures.transfer(ana, main, bens, "10.00");
        String activity = "/api/v1/accounts/" + main.id() + "/activity";
        String token = bearer(ana.email());

        mvc.perform(get(activity).header("Authorization", token))
                .andExpect(jsonPath("$.totalItems").value(2));
        mvc.perform(get(activity + "?q=searchable").header("Authorization", token))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].type").value("TRANSFER"));
        mvc.perform(get(activity + "?direction=IN").header("Authorization", token))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].type").value("DEPOSIT"));
        mvc.perform(get(activity + "?q=%25").header("Authorization", token))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    private String bearer(String email) throws Exception {
        return "Bearer "
                + SignIn.read(json, SignIn.customerLogin(mvc, email, Fixtures.PASSWORD))
                        .get("tokens")
                        .get("accessToken")
                        .asString();
    }
}
