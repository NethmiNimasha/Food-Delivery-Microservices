package com.fooddelivery.order.entity;

import com.fooddelivery.common.event.OrderStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderEntityTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void addRemoveAndClearItemsMaintainAssociationAndRecalculateTotal() {
        Order order = createValidOrder();
        OrderItem burger = new OrderItem("menu-1", "Classic Burger", 2, new BigDecimal("12.50"));
        OrderItem fries = new OrderItem("menu-2", "Loaded Fries", 3, new BigDecimal("4.25"));

        order.addItem(burger);
        order.addItem(fries);

        assertThat(order.getItems()).containsExactly(burger, fries);
        assertThat(burger.getOrder()).isSameAs(order);
        assertThat(fries.getOrder()).isSameAs(order);
        assertThat(burger.getSubtotal()).isEqualByComparingTo("25.00");
        assertThat(fries.getSubtotal()).isEqualByComparingTo("12.75");
        assertThat(order.getTotalAmount()).isEqualByComparingTo("37.75");

        order.removeItem(burger);
        assertThat(order.getItems()).containsExactly(fries);
        assertThat(burger.getOrder()).isNull();
        assertThat(order.getTotalAmount()).isEqualByComparingTo("12.75");

        order.clearItems();
        assertThat(order.getItems()).isEmpty();
        assertThat(fries.getOrder()).isNull();
        assertThat(order.getTotalAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void setItemsReplacesExistingItemsSafely() {
        Order order = createValidOrder();
        OrderItem initial = new OrderItem("menu-1", "Pizza", 1, new BigDecimal("15.00"));
        order.addItem(initial);

        OrderItem replacement = new OrderItem("menu-2", "Pasta", 2, new BigDecimal("9.50"));
        order.setItems(List.of(replacement));

        assertThat(initial.getOrder()).isNull();
        assertThat(order.getItems()).containsExactly(replacement);
        assertThat(replacement.getOrder()).isSameAs(order);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("19.00");

        order.setItems(order.getItems());
        assertThat(order.getItems()).containsExactly(replacement);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("19.00");
    }

    @Test
    void lifecycleTransitionsFollowCanonicalFlow() {
        Order order = createValidOrder();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(order.isCancellable()).isTrue();
        assertThat(order.isTerminal()).isFalse();

        order.transitionTo(OrderStatus.RESTAURANT_ACCEPTED);
        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY_FOR_PICKUP);
        order.assignDeliveryPartner("partner-77");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        assertThat(order.getDeliveryPartnerId()).isEqualTo("partner-77");
        assertThat(order.isCancellable()).isTrue();

        order.transitionTo(OrderStatus.PICKED_UP);
        assertThat(order.isCancellable()).isFalse();

        order.transitionTo(OrderStatus.OUT_FOR_DELIVERY);
        order.transitionTo(OrderStatus.DELIVERED);

        assertThat(order.isTerminal()).isTrue();
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.CANCELLED))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidTransitionsAndBlankPartnerAreRejected() {
        Order order = createValidOrder();

        assertThatThrownBy(() -> order.transitionTo(OrderStatus.DELIVERED))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> order.transitionTo(null))
                .isInstanceOf(IllegalArgumentException.class);

        order.transitionTo(OrderStatus.RESTAURANT_ACCEPTED);
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.REJECTED))
                .isInstanceOf(IllegalStateException.class);

        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY_FOR_PICKUP);
        assertThatThrownBy(() -> order.assignDeliveryPartner("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validationConstraintsEnforceDomainInvariants() {
        Order invalidOrder = new Order("", "rest-1", 95.0, -185.0, "");
        OrderItem invalidItem = new OrderItem("", "", 0, new BigDecimal("-1.00"));
        invalidOrder.addItem(invalidItem);

        Set<ConstraintViolation<Order>> violations = validator.validate(invalidOrder);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains(
                        "customerId",
                        "deliveryLatitude",
                        "deliveryLongitude",
                        "deliveryAddress",
                        "items[0].menuItemId",
                        "items[0].itemName",
                        "items[0].quantity",
                        "items[0].unitPrice"
                );
    }

    @Test
    void entityEqualityUsesAssignedIdentifierSafely() {
        OrderItem item1 = new OrderItem("m-1", "Item 1", 1, new BigDecimal("5.00"));
        OrderItem item2 = new OrderItem("m-1", "Item 1", 1, new BigDecimal("5.00"));
        assertThat(item1).isNotEqualTo(item2);

        item1.setId(10L);
        item2.setId(10L);
        assertThat(item1).isEqualTo(item2);
        assertThat(item1.hashCode()).isEqualTo(item2.hashCode());

        Order order1 = createValidOrder();
        Order order2 = createValidOrder();
        assertThat(order1).isNotEqualTo(order2);

        order2.setId(order1.getId());
        assertThat(order1).isEqualTo(order2);
    }

    @Test
    void lifecycleCallbacksPopulateDefaultsAndKeepNullItemSubtotalSafe() {
        Order order = new Order();
        order.setCustomerId("cust-1");
        order.setRestaurantId("rest-1");
        order.setDeliveryLatitude(6.9);
        order.setDeliveryLongitude(79.8);
        order.setDeliveryAddress("Colombo");
        order.setStatus(null);
        order.setTotalAmount(null);

        order.onCreate();

        assertThat(order.getId()).isNotBlank();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(order.getCreatedAt()).isNotNull();
        assertThat(order.getUpdatedAt()).isNotNull();
        assertThat(order.getTotalAmount()).isEqualByComparingTo("0.00");

        OrderItem blankItem = new OrderItem();
        assertThat(blankItem.getSubtotal()).isEqualByComparingTo("0.00");
        assertThat(order.toString()).contains("cust-1");
        assertThat(blankItem.toString()).contains("OrderItem");

        var initialUpdatedAt = order.getUpdatedAt();
        order.onUpdate();
        assertThat(order.getUpdatedAt()).isAfterOrEqualTo(initialUpdatedAt);
    }

    @Test
    void orderStatusHistoryCapturesAuditFieldsAndEnforcesEquality() {
        Order order = createValidOrder();
        OrderStatusHistory history1 = new OrderStatusHistory(
                order,
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                "restaurant-202",
                "Accepted by kitchen");

        assertThat(history1.getOrder()).isSameAs(order);
        assertThat(history1.getFromStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(history1.getToStatus()).isEqualTo(OrderStatus.RESTAURANT_ACCEPTED);
        assertThat(history1.getChangedBy()).isEqualTo("restaurant-202");
        assertThat(history1.getReason()).isEqualTo("Accepted by kitchen");
        assertThat(history1.getChangedAt()).isNotNull();
        assertThat(validator.validate(history1)).isEmpty();
        assertThat(history1.toString()).contains(order.getId()).contains("RESTAURANT_ACCEPTED");

        OrderStatusHistory history2 = new OrderStatusHistory();
        history2.setOrder(order);
        history2.setFromStatus(null);
        history2.setToStatus(OrderStatus.ORDER_PLACED);
        history2.setChangedBy("cust-101");
        history2.onCreate();
        assertThat(history2.getChangedAt()).isNotNull();

        assertThat(history1).isNotEqualTo(history2);
        history1.setId(5L);
        history2.setId(5L);
        assertThat(history1).isEqualTo(history2);
        assertThat(history1.hashCode()).isEqualTo(history2.hashCode());
    }

    @Test
    void cancelEnforcesCancellableStatusesAcrossLifecycle() {
        Set<OrderStatus> cancellableStatuses = EnumSet.of(
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                OrderStatus.PREPARING,
                OrderStatus.READY_FOR_PICKUP,
                OrderStatus.DELIVERY_PARTNER_ASSIGNED);

        for (OrderStatus status : OrderStatus.values()) {
            Order order = createValidOrder();
            order.setStatus(status);
            if (cancellableStatuses.contains(status)) {
                assertThat(order.isCancellable()).isTrue();
                order.cancel();
                assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
                assertThat(order.isTerminal()).isTrue();
                assertThat(order.isCancellable()).isFalse();
            } else {
                assertThat(order.isCancellable()).isFalse();
                assertThatThrownBy(order::cancel)
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining(status.name());
            }
        }
    }

    private Order createValidOrder() {
        return new Order("cust-101", "rest-202", 6.9271, 79.8612, "123 Galle Road, Colombo");
    }
}
