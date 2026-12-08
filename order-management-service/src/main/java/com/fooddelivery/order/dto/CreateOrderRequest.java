package com.fooddelivery.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request payload for creating a new customer food order.
 */
public record CreateOrderRequest(
        @NotBlank(message = "Customer ID is required")
        @Size(max = 64, message = "Customer ID must not exceed 64 characters")
        String customerId,

        @NotBlank(message = "Restaurant ID is required")
        @Size(max = 64, message = "Restaurant ID must not exceed 64 characters")
        String restaurantId,

        @NotNull(message = "Delivery latitude is required")
        @DecimalMin(value = "-90.0", message = "Delivery latitude must be between -90 and 90")
        @DecimalMax(value = "90.0", message = "Delivery latitude must be between -90 and 90")
        Double deliveryLatitude,

        @NotNull(message = "Delivery longitude is required")
        @DecimalMin(value = "-180.0", message = "Delivery longitude must be between -180 and 180")
        @DecimalMax(value = "180.0", message = "Delivery longitude must be between -180 and 180")
        Double deliveryLongitude,

        @NotBlank(message = "Delivery address is required")
        @Size(max = 255, message = "Delivery address must not exceed 255 characters")
        String deliveryAddress,

        @NotEmpty(message = "Order must contain at least one item")
        List<@NotNull(message = "Order item must not be null") @Valid OrderItemRequest> items
) {
}
