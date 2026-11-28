package com.fooddelivery.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Event published when a customer places a validated order.
 */
public record OrderCreatedEvent(
        String eventId,
        String eventType,
        String orderId,
        String customerId,
        String restaurantId,
        BigDecimal totalAmount,
        List<OrderItemPayload> items,
        GeoPoint deliveryLocation,
        Instant timestamp
) {
    public record OrderItemPayload(
            String menuItemId,
            String name,
            int quantity,
            BigDecimal unitPrice
    ) {
    }

    public record GeoPoint(
            double latitude,
            double longitude
    ) {
    }
}
