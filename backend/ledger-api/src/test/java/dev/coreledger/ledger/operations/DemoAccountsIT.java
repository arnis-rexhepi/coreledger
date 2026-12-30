package dev.coreledger.ledger.operations;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.SignIn;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/**
 * Demo users are shared by every visitor, so one visitor must not be able to lock the others out
 * or see where they are signed in from.
 */
@IntegrationTest
@AutoConfigureMockMvc
@TestPropertySource(
        properties = {
            "coreledger.bootstrap.demo-data=true",
            "coreledger.bootstrap.demo-password=demo-password-123",
            "coreledger.bootstrap.demo-staff-totp-secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"
        })
class DemoAccountsIT {

    private static final String ANA = "ana.lopez@example.com";
    private static final String PASSWORD = "demo-password-123";

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    private String signInAsAna() throws Exception {
        return "Bearer "
                + SignIn.read(json, SignIn.customerLogin(mvc, ANA, PASSWORD))
                        .get("tokens")
                        .get("accessToken")
                        .asString();
    }

    @Test
    void demoUsersCannotChangeTheirSignInSettings() throws Exception {
        String ana = signInAsAna();

        mvc.perform(get("/api/v1/me").header("Authorization", ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demo").value(true));
        mvc.perform(put("/api/v1/me/password")
                        .header("Authorization", ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"%s\",\"newPassword\":\"a-brand-new-password\"}"
                                .formatted(PASSWORD)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/me")
                        .header("Authorization", ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Someone Else\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/me/two-factor/setup").header("Authorization", ana))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/me/sessions/sign-out-others").header("Authorization", ana))
                .andExpect(status().isForbidden());

        // The password still works for the next visitor.
        SignIn.customerLogin(mvc, ANA, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void demoUsersOnlySeeTheirOwnSession() throws Exception {
        signInAsAna();
        signInAsAna();
        String ana = signInAsAna();

        mvc.perform(get("/api/v1/me/sessions").header("Authorization", ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].current").value(true));
    }
}
