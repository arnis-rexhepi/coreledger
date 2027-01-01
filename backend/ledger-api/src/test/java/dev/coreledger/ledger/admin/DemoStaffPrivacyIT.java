package dev.coreledger.ledger.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.UserRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Anyone can enter the public demo as the shared demo staff member. These tests check that this
 * account never sees the private details of people who signed up for real, while real staff do.
 */
@IntegrationTest
@AutoConfigureMockMvc
class DemoStaffPrivacyIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    Fixtures fixtures;

    @Autowired
    UserRepository users;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    StaffPrivacy privacy;

    @Autowired
    BankClock clock;

    @Autowired
    AccountRepository accounts;

    // A surname no other test uses, so searches only find this test's customer.
    private final String surname = "Privacytest" + UUID.randomUUID().toString().substring(0, 8);

    private AuthenticatedUser maria;
    private AccountDto mariaAccount;
    private AccountDto tomAccount;
    private AccountDto anaAccount;
    private String demoStaff;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        maria = fixtures.customer("Maria " + surname);
        mariaAccount = fixtures.fundedAccount(maria, "EUR", "500.00");
        tomAccount = fixtures.account(fixtures.customer("Tom Real"), "EUR");
        AuthenticatedUser ana = fixtures.customer("Ana Lopez");
        anaAccount = fixtures.account(ana, "EUR");

        AuthenticatedUser riley = fixtures.user("Riley Morgan", Role.OPERATOR);
        demoStaff = SignIn.firstStaffSignIn(mvc, json, riley.email(), clock.instant())
                .bearer();
        admin = SignIn.firstStaffSignIn(mvc, json, fixtures.admin().email(), clock.instant())
                .bearer();
        transactionTemplate.executeWithoutResult(_ -> users.markDemo(List.of(riley.email(), ana.email())));

        // Maria signs in once, which leaves her email and IP address in the audit log.
        SignIn.customerLogin(mvc, maria.email(), Fixtures.PASSWORD).andExpect(status().isOk());
    }

    @Test
    void demoStaffSeeRealCustomersMasked() throws Exception {
        mvc.perform(get("/api/v1/admin/customers/" + maria.id()).header("Authorization", demoStaff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.fullName").value("Maria " + surname.charAt(0) + "."))
                .andExpect(jsonPath("$.customer.email").value("m•••@e•••.com"))
                .andExpect(jsonPath("$.accounts[0].name").value("EUR account"));

        mvc.perform(get("/api/v1/admin/customers/" + maria.id()).header("Authorization", admin))
                .andExpect(jsonPath("$.customer.fullName").value("Maria " + surname))
                .andExpect(jsonPath("$.customer.email").value(maria.email()))
                .andExpect(jsonPath("$.accounts[0].name").value("Test EUR"));
    }

    @Test
    void demoStaffCannotFindRealCustomersBySearching() throws Exception {
        for (String search : List.of(surname, maria.email())) {
            mvc.perform(get("/api/v1/admin/customers").param("search", search).header("Authorization", demoStaff))
                    .andExpect(jsonPath("$.totalItems").value(0));
            mvc.perform(get("/api/v1/admin/customers").param("search", search).header("Authorization", admin))
                    .andExpect(jsonPath("$.totalItems").value(1));
        }
    }

    @Test
    void demoStaffSeeShortNamesAndNoTypedTextOnRealPayments() throws Exception {
        LedgerTransaction realOnly = fixtures.transfer(maria, mariaAccount, tomAccount, "20.00");
        LedgerTransaction toDemo = fixtures.transfer(maria, mariaAccount, anaAccount, "15.00");

        mvc.perform(get("/api/v1/transactions/" + realOnly.getId()).header("Authorization", demoStaff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source.holderName").value("Maria " + surname.charAt(0) + "."))
                .andExpect(jsonPath("$.destination.holderName").value("Tom R."))
                .andExpect(jsonPath("$.description").doesNotExist());

        // A payment to a demo customer is already visible to every visitor who enters as that customer.
        mvc.perform(get("/api/v1/transactions/" + toDemo.getId()).header("Authorization", demoStaff))
                .andExpect(jsonPath("$.destination.holderName").value("Ana Lopez"))
                .andExpect(jsonPath("$.source.holderName").value("Maria " + surname.charAt(0) + "."))
                .andExpect(jsonPath("$.description").value("Test transfer"));

        mvc.perform(get("/api/v1/transactions/" + realOnly.getId()).header("Authorization", admin))
                .andExpect(jsonPath("$.source.holderName").value("Maria " + surname))
                .andExpect(jsonPath("$.description").value("Test transfer"));
    }

    @Test
    void demoStaffCanOnlyOpenDemoCustomersAccountPages() throws Exception {
        String mariaActivity = "/api/v1/accounts/" + mariaAccount.id() + "/activity";

        mvc.perform(get(mariaActivity).header("Authorization", demoStaff)).andExpect(status().isNotFound());
        mvc.perform(get(mariaActivity).header("Authorization", admin)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/accounts/" + anaAccount.id() + "/activity").header("Authorization", demoStaff))
                .andExpect(status().isOk());
    }

    @Test
    void demoStaffNeverSeeIpAddressesOrRealPeoplesEmailsInTheAuditLog() throws Exception {
        JsonNode masked = read(mvc.perform(get("/api/v1/admin/audit-log")
                .param("actorId", maria.id().toString())
                .header("Authorization", demoStaff)));
        assertThat(masked.get("items")).isNotEmpty();
        masked.get("items").forEach(entry -> {
            assertThat(entry.get("actorEmail").asString()).isEqualTo("m•••@e•••.com");
            assertThat(entry.get("ipAddress").isNull()).isTrue();
            assertThat(entry.get("details").isNull()).isTrue();
        });

        JsonNode full = read(mvc.perform(get("/api/v1/admin/audit-log")
                .param("actorId", maria.id().toString())
                .header("Authorization", admin)));
        assertThat(full.get("items").get(0).get("actorEmail").asString()).isEqualTo(maria.email());
    }

    @Test
    void staffCannotAddOrTakeMoneyFromCustomersAccounts() throws Exception {
        long before = accounts.findById(mariaAccount.id()).orElseThrow().getBalanceMinor();
        String body = "{\"accountId\":\"" + mariaAccount.id() + "\",\"amount\":\"100.00\"}";

        for (String staff : List.of(demoStaff, admin)) {
            for (String path : List.of("/api/v1/deposits", "/api/v1/withdrawals")) {
                mvc.perform(post(path)
                                .header("Authorization", staff)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isNotFound());
            }
        }

        assertThat(accounts.findById(mariaAccount.id()).orElseThrow().getBalanceMinor())
                .isEqualTo(before);
    }

    @Test
    void eventPayloadsHideTypedTextUnlessTheyOnlyConcernDemoCustomers() {
        UUID demoCustomer = UUID.randomUUID();
        StaffPrivacy.View demoView = new StaffPrivacy.View(true, Set.of(demoCustomer), Set.of());
        String aboutReal =
                "{\"customerId\":\"" + UUID.randomUUID() + "\",\"description\":\"Rent\",\"amount\":\"5.00\"}";
        String aboutDemo = "{\"customerId\":\"" + demoCustomer + "\",\"description\":\"Rent\"}";

        assertThat(privacy.eventPayload(demoView, aboutReal))
                .contains("\"description\":\"•••\"")
                .contains("\"amount\":\"5.00\"");
        assertThat(privacy.eventPayload(demoView, aboutDemo)).isEqualTo(aboutDemo);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(
                result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
