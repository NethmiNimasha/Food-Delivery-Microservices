package com.fooddelivery.common.event;

/**
 * Canonical order lifecycle states across the platform.
 */
public enum OrderStatus {
    ORDER_PLACED,
    RESTAURANT_ACCEPTED,
    PREPARING,
    READY_FOR_PICKUP,
    DELIVERY_PARTNER_ASSIGNED,
    PICKED_UP,
    OUT_FOR_DELIVERY,
    DELIVERED,
    REJECTED,
    CANCELLED
}
