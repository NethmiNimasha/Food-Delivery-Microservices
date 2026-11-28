package com.fooddelivery.common.event;

import java.time.Instant;

/**
 * Event published when food preparation completes and the order is ready for pickup.
 */
public record FoodReadyEvent(
        String eventId,
        String eventType,
        String orderId,
        String restaurantId,
        double pickupLatitude,
        double pickupLongitude,
        Instant timestamp
) {
}
