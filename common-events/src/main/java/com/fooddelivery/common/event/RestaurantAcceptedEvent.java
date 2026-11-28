package com.fooddelivery.common.event;

import java.time.Instant;

/**
 * Event published when a restaurant accepts a customer order.
 */
public record RestaurantAcceptedEvent(
        String eventId,
        String eventType,
        String orderId,
        String restaurantId,
        int estimatedPrepMinutes,
        Instant timestamp
) {
}
