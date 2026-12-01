package com.fooddelivery.order.dto;

import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.entity.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * REST response payload representing a customer order and its line items.
 */
public record OrderResponse(
        String id,
        String customerId,
        String restaurantId,
        String deliveryPartnerId,
        OrderStatus status,
        BigDecimal totalAmount,
        Double deliveryLatitude,
        Double deliveryLongitude,
        String deliveryAddress,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
    public static OrderResponse from(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(OrderItemResponse::from)
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getCustomerId(),
                order.getRestaurantId(),
                order.getDeliveryPartnerId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getDeliveryLatitude(),
                order.getDeliveryLongitude(),
                order.getDeliveryAddress(),
                itemResponses,
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
