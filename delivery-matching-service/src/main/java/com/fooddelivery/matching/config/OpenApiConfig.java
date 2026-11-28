package com.fooddelivery.matching.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI specification configuration for Delivery Matching Service.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI matchingServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Delivery Matching Service API")
                        .version("1.0.0")
                        .description("Discovers nearby delivery partners and manages delivery assignments"));
    }
}
