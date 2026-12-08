package com.fooddelivery.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for cancelling a customer order.
 */
public record CancelOrderRequest(
        @NotBlank(message = "Cancelled-by actor is required")
        @Size(max = 64, message = "Cancelled-by actor must not exceed 64 characters")
        String cancelledBy,

        @Size(max = 255, message = "Cancellation reason must not exceed 255 characters")
        String reason
) {
}
