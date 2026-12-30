package dev.coreledger.ledger.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.ledger.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the OpenAPI document to build/openapi/openapi.json. The web app generates its
 * TypeScript types from this file, so the frontend can't drift from the real API.
 */
@IntegrationTest
@AutoConfigureMockMvc
class OpenApiExportIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void exportsTheApiDescription() throws Exception {
        String body = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        // Pretty-printed and with a fixed server URL, so the file only changes when the API does.
        var tree = (tools.jackson.databind.node.ObjectNode) json.readTree(body);
        tree.remove("servers");
        Path target = Path.of("build", "openapi", "openapi.json");
        Files.createDirectories(target.getParent());
        Files.writeString(target, json.writerWithDefaultPrettyPrinter().writeValueAsString(tree) + "\n");
    }
}
