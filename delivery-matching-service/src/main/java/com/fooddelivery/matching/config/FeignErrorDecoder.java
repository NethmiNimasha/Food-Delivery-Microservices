package com.fooddelivery.matching.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.dto.ErrorResponse;
import feign.Response;
import feign.codec.ErrorDecoder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Translates downstream OpenFeign HTTP errors into domain exceptions so 4xx responses
 * do not trip Resilience4j circuit breakers while 5xx responses remain FeignExceptions.
 */
public class FeignErrorDecoder implements ErrorDecoder {

    private final ObjectMapper objectMapper;
    private final ErrorDecoder defaultDecoder = new Default();

    public FeignErrorDecoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        String message = extractMessage(response);
        return switch (response.status()) {
            case 400, 404 -> new IllegalArgumentException(message);
            case 409 -> new IllegalStateException(message);
            default -> defaultDecoder.decode(methodKey, response);
        };
    }

    private String extractMessage(Response response) {
        String fallback = "Downstream service call failed with HTTP " + response.status();
        if (response.body() == null) {
            return fallback;
        }
        try (InputStream bodyStream = response.body().asInputStream()) {
            byte[] rawBytes = bodyStream.readAllBytes();
            if (rawBytes.length == 0) {
                return fallback;
            }
            ErrorResponse errorResponse = objectMapper.readValue(rawBytes, ErrorResponse.class);
            if (errorResponse.message() != null && !errorResponse.message().isBlank()) {
                return errorResponse.message();
            }
            return new String(rawBytes, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return fallback;
        }
    }
}
