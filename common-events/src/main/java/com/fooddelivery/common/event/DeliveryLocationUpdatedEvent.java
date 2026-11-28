package com.fooddelivery.common.event;

import java.time.Instant;

/**
 * Event published when a delivery partner sends a GPS location update.
 */
public record DeliveryLocationUpdatedEvent(
        String eventId,
        String eventType,
        String partnerId,
        String orderId,
        double latitude,
        double longitude,
        Instant timestamp
) {
}
