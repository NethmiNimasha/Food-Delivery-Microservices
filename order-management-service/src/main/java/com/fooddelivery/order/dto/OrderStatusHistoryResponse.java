package com.fooddelivery.order.dto;

import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.entity.OrderStatusHistory;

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
    public static OrderStatusHistoryResponse from(OrderStatusHistory history) {
        return new OrderStatusHistoryResponse(
                history.getId(),
                history.getOrder().getId(),
                history.getFromStatus(),
                history.getToStatus(),
                history.getChangedBy(),
                history.getReason(),
                history.getChangedAt());
    }
}
