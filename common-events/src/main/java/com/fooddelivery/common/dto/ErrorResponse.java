package com.fooddelivery.common.dto;

import java.time.Instant;

/**
 * Standard REST error payload returned across all microservices.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        String correlationId
) {
}
