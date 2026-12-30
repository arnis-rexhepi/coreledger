package dev.coreledger.ledger.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/** OpenAPI document shown in Swagger UI and used to generate the web app's TypeScript types. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI coreLedgerOpenApi() {
        return new OpenAPI()
                .info(new Info().title("CoreLedger API").version("v1").description("""
                                Double-entry banking ledger. Money endpoints require an `Idempotency-Key` header: \
                                repeating a request with the same key returns the original result instead of moving money twice. \
                                All amounts are decimal strings with an ISO 4217 currency code."""))
                .components(new Components()
                        .addSecuritySchemes(
                                "bearer",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }

    /**
     * Names each operation after its controller and method (for example "accountActivity")
     * instead of springdoc's "list_1", and marks the Idempotency-Key header as required.
     */
    @Bean
    OperationCustomizer readableOperations() {
        return (operation, handlerMethod) -> {
            String controller = handlerMethod.getBeanType().getSimpleName().replace("Controller", "");
            String method = handlerMethod.getMethod().getName();
            operation.setOperationId(StringUtils.uncapitalize(controller) + StringUtils.capitalize(method));
            if (operation.getParameters() != null) {
                operation.getParameters().stream()
                        .filter(parameter -> "Idempotency-Key".equals(parameter.getName()))
                        .forEach(parameter -> parameter.setRequired(true));
            }
            return operation;
        };
    }

    /**
     * Java fields are non-null unless marked {@code @Nullable}, so every other field is listed as
     * required. Generated clients then know which values are always present.
     */
    @Bean
    OpenApiCustomizer requiredUnlessNullable() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            for (Schema<?> schema : openApi.getComponents().getSchemas().values()) {
                // The swagger model API returns a raw Map<String, Schema>; we only read from it.
                @SuppressWarnings("rawtypes")
                Map<String, Schema> properties = schema.getProperties();
                if (properties == null) {
                    continue;
                }
                List<String> required =
                        new ArrayList<>(schema.getRequired() == null ? List.of() : schema.getRequired());
                properties.forEach((name, property) -> {
                    if (!isNullable(property) && !required.contains(name)) {
                        required.add(name);
                    }
                });
                schema.setRequired(required);
            }
        };
    }

    private static boolean isNullable(Schema<?> property) {
        if (Boolean.TRUE.equals(property.getNullable())) {
            return true;
        }
        if (property.getTypes() != null && property.getTypes().contains("null")) {
            return true;
        }
        return property.getOneOf() != null && property.getOneOf().stream().anyMatch(OpenApiConfig::isNullable);
    }
}
