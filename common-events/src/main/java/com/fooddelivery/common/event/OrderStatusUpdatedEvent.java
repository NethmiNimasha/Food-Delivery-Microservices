package com.fooddelivery.common.event;

import java.time.Instant;

/**
 * Event published whenever an order transitions between lifecycle statuses.
 */
public record OrderStatusUpdatedEvent(
        String eventId,
        String eventType,
        String orderId,
        OrderStatus previousStatus,
        OrderStatus newStatus,
        String actorType,
        String reason,
        Instant timestamp
) {
}
