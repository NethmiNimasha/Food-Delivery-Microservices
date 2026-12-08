package com.fooddelivery.order.service;

import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTotalCalculatorTest {

    private final OrderTotalCalculator calculator = new OrderTotalCalculator();

    @Test
    void calculateItemSubtotalNormalizesScaleAndMultipliesQuantity() {
        BigDecimal subtotal = calculator.calculateItemSubtotal(new BigDecimal("12.345"), 3);

        assertThat(subtotal).isEqualByComparingTo("37.05");
        assertThat(subtotal.scale()).isEqualTo(2);
    }

    @Test
    void calculateItemSubtotalAllowsZeroUnitPriceForPromotionalItems() {
        BigDecimal subtotal = calculator.calculateItemSubtotal(BigDecimal.ZERO, 2);

        assertThat(subtotal).isEqualByComparingTo("0.00");
        assertThat(subtotal.scale()).isEqualTo(2);
    }

    @Test
    void calculateOrderTotalSumsMultipleItemsWithTwoDecimalPrecision() {
        List<OrderItem> items = List.of(
                new OrderItem("m-1", "Chicken Kottu", 2, new BigDecimal("1250.50")),
                new OrderItem("m-2", "Mango Lassi", 3, new BigDecimal("350.255")),
                new OrderItem("m-3", "Extra Sauce", 1, new BigDecimal("0.00"))
        );

        BigDecimal total = calculator.calculateOrderTotal(items);

        // 2 * 1250.50 = 2501.00; 3 * 350.26 = 1050.78; sum = 3551.78
        assertThat(total).isEqualByComparingTo("3551.78");
        assertThat(total.scale()).isEqualTo(2);
    }

    @Test
    void calculateTotalFromRequestsComputesExactTotal() {
        List<OrderItemRequest> requests = List.of(
                new OrderItemRequest("m-1", "Burger", 2, new BigDecimal("14.99")),
                new OrderItemRequest("m-2", "Fries", 1, new BigDecimal("4.50"))
        );

        BigDecimal total = calculator.calculateTotalFromRequests(requests);

        assertThat(total).isEqualByComparingTo("34.48");
    }

    @Test
    void calculateAndApplyTotalUpdatesOrderTotalAmount() {
        Order order = new Order("cust-1", "rest-1", 6.9271, 79.8612, "Colombo");
        order.addItem(new OrderItem("m-1", "Pizza", 2, new BigDecimal("15.25")));
        order.addItem(new OrderItem("m-2", "Soda", 4, new BigDecimal("2.10")));
        order.setTotalAmount(BigDecimal.ZERO);

        BigDecimal applied = calculator.calculateAndApplyTotal(order);

        assertThat(applied).isEqualByComparingTo("38.90");
        assertThat(order.getTotalAmount()).isEqualByComparingTo("38.90");
    }

    @Test
    void rejectsInvalidPricesQuantitiesNullsAndEmptyCollections() {
        assertThatThrownBy(() -> calculator.calculateItemSubtotal(null, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateItemSubtotal(new BigDecimal("-0.01"), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateItemSubtotal(new BigDecimal("10.00"), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateItemSubtotal(new BigDecimal("10.00"), null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> calculator.calculateOrderTotal(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateOrderTotal(Arrays.asList((OrderItem) null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateTotalFromRequests(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculateAndApplyTotal(null))
                .isInstanceOf(IllegalArgumentException.class);

        Order emptyOrder = new Order("cust-1", "rest-1", 6.9271, 79.8612, "Colombo");
        assertThatThrownBy(() -> calculator.calculateAndApplyTotal(emptyOrder))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsTotalsExceedingDecimal12Scale2Limit() {
        List<OrderItemRequest> oversized = List.of(
                new OrderItemRequest("m-1", "Catering Banquet", 2, new BigDecimal("6000000000.00"))
        );

        assertThatThrownBy(() -> calculator.calculateTotalFromRequests(oversized))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum");
    }
}
