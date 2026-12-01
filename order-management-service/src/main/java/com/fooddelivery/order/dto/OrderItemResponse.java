package com.fooddelivery.order.dto;

import com.fooddelivery.order.entity.OrderItem;

import java.math.BigDecimal;

/**
 * REST response payload representing a single line item in an order.
 */
public record OrderItemResponse(
        Long id,
        String menuItemId,
        String itemName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal
) {
    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getMenuItemId(),
                item.getItemName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getSubtotal());
    }
}
