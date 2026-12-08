package com.fooddelivery.order.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Line-item payload within a {@link CreateOrderRequest}.
 */
public record OrderItemRequest(
        @NotBlank(message = "Menu item ID is required")
        @Size(max = 64, message = "Menu item ID must not exceed 64 characters")
        String menuItemId,

        @NotBlank(message = "Item name is required")
        @Size(max = 150, message = "Item name must not exceed 150 characters")
        String itemName,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0.00", message = "Unit price must be non-negative")
        @DecimalMax(value = "99999999.99", message = "Unit price must not exceed 99999999.99")
        BigDecimal unitPrice
) {
}
