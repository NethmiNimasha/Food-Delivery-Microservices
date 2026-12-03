package com.fooddelivery.order.exception;

/**
 * Thrown when an order cannot be found for the requested identifier.
 */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(String orderId) {
        super("Order not found with id: " + orderId);
    }
}
