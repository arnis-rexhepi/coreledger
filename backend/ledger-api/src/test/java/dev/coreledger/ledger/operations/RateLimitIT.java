package dev.coreledger.ledger.operations;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Too many sign-in attempts from one client get a 429 answer. */
@IntegrationTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "coreledger.rate-limits.enabled=true")
class RateLimitIT {

    @Autowired
    MockMvc mvc;

    @Test
    void theEleventhSignInWithinAMinuteIsRefused() throws Exception {
        for (int i = 0; i < 10; i++) {
            SignIn.customerLogin(mvc, "guess" + i + "@example.com", "not-the-password")
                    .andExpect(status().isUnauthorized());
        }
        SignIn.customerLogin(mvc, "guess@example.com", "not-the-password")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
