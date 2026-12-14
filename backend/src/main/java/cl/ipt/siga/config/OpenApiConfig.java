package cl.ipt.siga.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI documentation. Swagger UI: /swagger-ui.html  ·  JSON: /v3/api-docs
 * Every endpoint needs a Keycloak token: use the "Authorize" button and paste it.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "SIGA IPT API",
                version = "1.0",
                description = "Sistema Integrado de Gestión Académica del Instituto Profesional Tecnológico"),
        security = @SecurityRequirement(name = "keycloak"))
@SecurityScheme(name = "keycloak", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
