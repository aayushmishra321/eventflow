package com.eventflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI eventFlowApi() {
        return new OpenAPI().info(new Info().title("EventFlow API").version("1")
                .description("Publish, subscribe, and track deliveries. WebSocket delivery uses /ws/messages."));
    }

    @Bean
    @Profile("secure")
    OpenApiCustomizer bearerSecurity() {
        Set<String> publicPaths = Set.of("/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
        return api -> {
            if (api.getComponents() == null) {
                api.setComponents(new io.swagger.v3.oas.models.Components());
            }
            api.getComponents().addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP)
                    .scheme("bearer").bearerFormat("JWT"));
            api.getPaths().forEach((path, item) -> {
                if (path.startsWith("/api/") && !publicPaths.contains(path)) {
                    item.readOperations().forEach(operation ->
                            operation.setSecurity(List.of(new SecurityRequirement().addList("bearer"))));
                }
            });
        };
    }
}
