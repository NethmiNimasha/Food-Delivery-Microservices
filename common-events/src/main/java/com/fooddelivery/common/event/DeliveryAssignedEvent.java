package com.fooddelivery.common.event;

import java.time.Instant;

/**
 * Event published when a delivery partner accepts an order delivery assignment.
 */
public record DeliveryAssignedEvent(
        String eventId,
        String eventType,
        String orderId,
        String assignmentId,
        String deliveryPartnerId,
        String status,
        Instant timestamp
) {
}
