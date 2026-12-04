package ca.banklite.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI at /swagger-ui.html with an "Authorize" button that accepts the JWT. */
@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI bankliteOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("BankLite API")
                        .version("1.0.0")
                        .description("Demo digital-banking API. Simulated money only - no real payments. "
                                + "Log in via POST /api/auth/login, then click Authorize and paste the token."))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
