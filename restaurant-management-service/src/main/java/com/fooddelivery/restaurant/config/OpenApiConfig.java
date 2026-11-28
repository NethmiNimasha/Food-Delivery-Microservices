package com.fooddelivery.restaurant.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI specification configuration for Restaurant Management Service.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI restaurantServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Restaurant Management Service API")
                        .version("1.0.0")
                        .description("Manages restaurants, menus, availability, and order preparation"));
    }
}
