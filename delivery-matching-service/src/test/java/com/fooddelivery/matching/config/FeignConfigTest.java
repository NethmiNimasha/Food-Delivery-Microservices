package com.fooddelivery.matching.config;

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
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-match-1");
        RequestInterceptor interceptor = new FeignConfig().correlationIdRequestInterceptor("delivery-matching-service");
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        assertThat(template.headers().get(HeaderNames.CORRELATION_ID)).containsExactly("corr-match-1");
        assertThat(template.headers().get(HeaderNames.SOURCE_SERVICE)).containsExactly("delivery-matching-service");
    }

    @Test
    void errorDecoderMaps400And409ToDomainExceptionsAndKeeps503AsFeignException() throws Exception {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://delivery-tracking-service/api/delivery-tracking/nearby",
                Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                null);

        String badRequestJson = objectMapper.writeValueAsString(
                new ErrorResponse(Instant.now(), 400, "Bad Request", "Invalid radius", "/api/delivery-tracking/nearby", "corr-1"));
        Response badRequest = Response.builder()
                .status(400)
                .reason("Bad Request")
                .request(request)
                .headers(Collections.emptyMap())
                .body(badRequestJson, StandardCharsets.UTF_8)
                .build();

        String conflictJson = objectMapper.writeValueAsString(
                new ErrorResponse(Instant.now(), 409, "Conflict", "Partner unavailable", "/api/delivery-tracking/nearby", "corr-1"));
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

        assertThat(errorDecoder.decode("TrackingClient#nearby", badRequest))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid radius");
        assertThat(errorDecoder.decode("TrackingClient#nearby", conflict))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Partner unavailable");
        assertThat(errorDecoder.decode("TrackingClient#nearby", unavailable))
                .isInstanceOf(FeignException.class);
    }
}
