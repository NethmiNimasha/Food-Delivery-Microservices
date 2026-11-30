package com.fooddelivery.matching.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.HeaderNames;
import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * OpenFeign timeout, logging, retry, error decoding, and tracing header propagation configuration.
 */
@Configuration
public class FeignConfig {

    @Bean
    public Request.Options feignRequestOptions(
            @Value("${spring.cloud.openfeign.client.config.default.connect-timeout:1000}") long connectTimeoutMs,
            @Value("${spring.cloud.openfeign.client.config.default.read-timeout:2000}") long readTimeoutMs) {
        return new Request.Options(connectTimeoutMs, TimeUnit.MILLISECONDS, readTimeoutMs, TimeUnit.MILLISECONDS, true);
    }

    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.BASIC;
    }

    @Bean
    public Retryer feignRetryer() {
        return Retryer.NEVER_RETRY;
    }

    @Bean
    public ErrorDecoder feignErrorDecoder(ObjectMapper objectMapper) {
        return new FeignErrorDecoder(objectMapper);
    }

    @Bean
    public RequestInterceptor correlationIdRequestInterceptor(
            @Value("${spring.application.name:delivery-matching-service}") String serviceName) {
        return template -> {
            template.header(HeaderNames.SOURCE_SERVICE, serviceName);
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                template.header(HeaderNames.CORRELATION_ID, correlationId);
            }
        };
    }
}
