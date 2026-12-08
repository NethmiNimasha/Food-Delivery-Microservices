package com.fooddelivery.order.dto;

import com.fooddelivery.common.event.OrderStatus;

import java.time.Instant;

/**
 * REST response payload representing an immutable order status transition history entry.
 */
public record OrderStatusHistoryResponse(
        Long id,
        String orderId,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        String changedBy,
        String reason,
        Instant changedAt
) {
}
