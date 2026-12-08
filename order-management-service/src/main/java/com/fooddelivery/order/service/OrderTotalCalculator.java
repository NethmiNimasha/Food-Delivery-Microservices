package com.fooddelivery.order.service;

import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.function.Function;

/**
 * Computes and validates monetary line-item subtotals and order totals
 * using two-decimal currency precision matching {@code DECIMAL(12, 2)} storage.
 */
@Component
public class OrderTotalCalculator {

    public static final int MONEY_SCALE = 2;
    public static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("9999999999.99");

    /**
     * Calculates a single line-item subtotal ({@code normalizedUnitPrice * quantity}).
     *
     * @throws IllegalArgumentException if {@code unitPrice} is null/negative or {@code quantity} is null/less than 1
     */
    public BigDecimal calculateItemSubtotal(BigDecimal unitPrice, Integer quantity) {
        if (unitPrice == null) {
            throw new IllegalArgumentException("Unit price must not be null");
        }
        if (unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit price must not be negative");
        }
        if (quantity == null || quantity < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }

        BigDecimal normalizedUnitPrice = unitPrice.setScale(MONEY_SCALE, MONEY_ROUNDING);
        return normalizedUnitPrice
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(MONEY_SCALE, MONEY_ROUNDING);
    }

    /**
     * Calculates the total amount for the supplied {@link OrderItem} collection.
     *
     * @throws IllegalArgumentException if {@code items} is null, contains a null item,
     *                                  or the resulting total exceeds {@link #MAX_ORDER_TOTAL}
     */
    public BigDecimal calculateOrderTotal(Collection<OrderItem> items) {
        if (items == null) {
            throw new IllegalArgumentException("Order items must not be null");
        }
        return sumAndValidate(items, OrderItem::getUnitPrice, OrderItem::getQuantity, "Order item must not be null");
    }

    /**
     * Calculates the total amount from a non-empty collection of {@link OrderItemRequest} items.
     *
     * @throws IllegalArgumentException if {@code items} is null/empty, contains a null element,
     *                                  or the resulting total exceeds {@link #MAX_ORDER_TOTAL}
     */
    public BigDecimal calculateTotalFromRequests(Collection<OrderItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }
        return sumAndValidate(
                items, OrderItemRequest::unitPrice, OrderItemRequest::quantity, "Order item request must not be null");
    }

    /**
     * Validates all line items on {@code order}, calculates the total amount,
     * and applies it to {@code order.totalAmount}.
     */
    public BigDecimal calculateAndApplyTotal(Order order) {
        if (order == null) {
            throw new IllegalArgumentException("Order must not be null");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }
        BigDecimal total = calculateOrderTotal(order.getItems());
        order.setTotalAmount(total);
        return total;
    }

    private <T> BigDecimal sumAndValidate(
            Collection<T> items,
            Function<T, BigDecimal> unitPriceExtractor,
            Function<T, Integer> quantityExtractor,
            String nullItemMessage) {
        BigDecimal total = BigDecimal.ZERO.setScale(MONEY_SCALE, MONEY_ROUNDING);
        for (T item : items) {
            if (item == null) {
                throw new IllegalArgumentException(nullItemMessage);
            }
            total = total.add(calculateItemSubtotal(
                    unitPriceExtractor.apply(item),
                    quantityExtractor.apply(item)));
        }
        BigDecimal scaled = total.setScale(MONEY_SCALE, MONEY_ROUNDING);
        if (scaled.compareTo(MAX_ORDER_TOTAL) > 0) {
            throw new IllegalArgumentException(
                    "Order total exceeds maximum supported amount of " + MAX_ORDER_TOTAL);
        }
        return scaled;
    }
}
