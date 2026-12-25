package com.fooddelivery.order.dto;

import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderStatusHistory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OrderDtoValidationTest {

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
    void createOrderRequestPassesWhenAllFieldsAreValid() {
        CreateOrderRequest request = new CreateOrderRequest(
                "cust-101",
                "rest-202",
                6.9271,
                79.8612,
                "123 Galle Road, Colombo",
                List.of(new OrderItemRequest("menu-1", "Chicken Kottu", 2, new BigDecimal("1250.00"))));

        Set<ConstraintViolation<CreateOrderRequest>> violations = validator.validate(request);
        assertThat(violations).isEmpty();
    }

    @Test
    void createOrderRequestRejectsNullItemElementsAndOversizedFields() {
        String over64 = "x".repeat(65);
        String over255 = "a".repeat(256);
        CreateOrderRequest request = new CreateOrderRequest(
                over64,
                over64,
                -91.0,
                181.0,
                over255,
                Collections.singletonList(null));

        Set<ConstraintViolation<CreateOrderRequest>> violations = validator.validate(request);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains(
                        "customerId",
                        "restaurantId",
                        "deliveryLatitude",
                        "deliveryLongitude",
                        "deliveryAddress",
                        "items[0].<list element>");
    }

    @Test
    void orderItemRequestEnforcesBoundsOnFields() {
        OrderItemRequest invalidItem = new OrderItemRequest(
                "",
                "n".repeat(151),
                0,
                new BigDecimal("100000000.00"));

        Set<ConstraintViolation<OrderItemRequest>> violations = validator.validate(invalidItem);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("menuItemId", "itemName", "quantity", "unitPrice");
    }

    @Test
    void updateOrderStatusRequestRequiresDeliveryPartnerWhenPartnerAssigned() {
        UpdateOrderStatusRequest missingPartner = new UpdateOrderStatusRequest(
                OrderStatus.DELIVERY_PARTNER_ASSIGNED,
                "matching-service",
                "Assigned nearest rider",
                "  ");

        Set<ConstraintViolation<UpdateOrderStatusRequest>> violations = validator.validate(missingPartner);
        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("Delivery partner ID is required when status is DELIVERY_PARTNER_ASSIGNED");

        UpdateOrderStatusRequest validAssigned = new UpdateOrderStatusRequest(
                OrderStatus.DELIVERY_PARTNER_ASSIGNED,
                "matching-service",
                "Assigned nearest rider",
                "partner-42");
        assertThat(validator.validate(validAssigned)).isEmpty();

        UpdateOrderStatusRequest validPreparing = new UpdateOrderStatusRequest(
                OrderStatus.PREPARING,
                "restaurant-1",
                null,
                null);
        assertThat(validator.validate(validPreparing)).isEmpty();
    }

    @Test
    void cancelOrderRequestValidatesActorAndReasonLength() {
        CancelOrderRequest invalid = new CancelOrderRequest("  ", "r".repeat(256));
        Set<ConstraintViolation<CancelOrderRequest>> violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("cancelledBy", "reason");

        CancelOrderRequest valid = new CancelOrderRequest("cust-101", "Changed my mind");
        assertThat(validator.validate(valid)).isEmpty();
    }

    @Test
    void orderStatusHistoryResponseRetainsAuditFields() {
        Instant now = Instant.parse("2026-12-08T08:00:00Z");
        OrderStatusHistoryResponse history = new OrderStatusHistoryResponse(
                10L,
                "order-101",
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                "restaurant-202",
                "Kitchen confirmed",
                now);

        assertThat(history.id()).isEqualTo(10L);
        assertThat(history.orderId()).isEqualTo("order-101");
        assertThat(history.fromStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(history.toStatus()).isEqualTo(OrderStatus.RESTAURANT_ACCEPTED);
        assertThat(history.changedBy()).isEqualTo("restaurant-202");
        assertThat(history.reason()).isEqualTo("Kitchen confirmed");
        assertThat(history.changedAt()).isEqualTo(now);

        Order order = new Order("cust-101", "rest-202", 6.9271, 79.8612, "Colombo");
        OrderStatusHistory entity = new OrderStatusHistory(
                order,
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                "restaurant-202",
                "Kitchen confirmed");
        entity.setId(11L);
        entity.setChangedAt(now);

        OrderStatusHistoryResponse mapped = OrderStatusHistoryResponse.from(entity);
        assertThat(mapped.id()).isEqualTo(11L);
        assertThat(mapped.orderId()).isEqualTo(order.getId());
        assertThat(mapped.fromStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(mapped.toStatus()).isEqualTo(OrderStatus.RESTAURANT_ACCEPTED);
        assertThat(mapped.changedBy()).isEqualTo("restaurant-202");
        assertThat(mapped.reason()).isEqualTo("Kitchen confirmed");
        assertThat(mapped.changedAt()).isEqualTo(now);
    }
}
