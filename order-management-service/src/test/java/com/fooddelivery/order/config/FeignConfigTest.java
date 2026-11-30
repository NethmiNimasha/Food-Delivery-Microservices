package com.fooddelivery.order.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.dto.ErrorResponse;
import feign.FeignException;
import feign.Request;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import feign.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class FeignConfigTest {

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final FeignErrorDecoder errorDecoder = new FeignErrorDecoder(objectMapper);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void requestInterceptorPropagatesCorrelationIdAndSourceService() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-order-1");
        RequestInterceptor interceptor = new FeignConfig().correlationIdRequestInterceptor("order-management-service");
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        assertThat(template.headers().get(HeaderNames.CORRELATION_ID)).containsExactly("corr-order-1");
        assertThat(template.headers().get(HeaderNames.SOURCE_SERVICE)).containsExactly("order-management-service");
    }

    @Test
    void errorDecoderMaps404And409ToDomainExceptionsAndKeeps503AsFeignException() throws Exception {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://restaurant-management-service/api/restaurants/r-1",
                Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                null);

        String notFoundJson = objectMapper.writeValueAsString(
                new ErrorResponse(Instant.now(), 404, "Not Found", "Restaurant not found", "/api/restaurants/r-1", "corr-1"));
        Response notFound = Response.builder()
                .status(404)
                .reason("Not Found")
                .request(request)
                .headers(Collections.emptyMap())
                .body(notFoundJson, StandardCharsets.UTF_8)
                .build();

        String conflictJson = objectMapper.writeValueAsString(
                new ErrorResponse(Instant.now(), 409, "Conflict", "Restaurant closed", "/api/restaurants/r-1", "corr-1"));
        Response conflict = Response.builder()
                .status(409)
                .reason("Conflict")
                .request(request)
                .headers(Collections.emptyMap())
                .body(conflictJson, StandardCharsets.UTF_8)
                .build();

        Response unavailable = Response.builder()
                .status(503)
                .reason("Service Unavailable")
                .request(request)
                .headers(Collections.emptyMap())
                .build();

        assertThat(errorDecoder.decode("RestaurantClient#get", notFound))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Restaurant not found");
        assertThat(errorDecoder.decode("RestaurantClient#get", conflict))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Restaurant closed");
        assertThat(errorDecoder.decode("RestaurantClient#get", unavailable))
                .isInstanceOf(FeignException.class);
    }
}
