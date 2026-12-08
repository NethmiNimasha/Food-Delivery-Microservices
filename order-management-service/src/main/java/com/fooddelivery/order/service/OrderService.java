package com.fooddelivery.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.dto.CreateOrderRequest;
import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.dto.OrderResponse;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderItem;
import com.fooddelivery.order.entity.OutboxEvent;
import com.fooddelivery.order.exception.OrderNotFoundException;
import com.fooddelivery.order.repository.OrderRepository;
import com.fooddelivery.order.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Application service orchestrating customer order operations, total calculation,
 * and transactional outbox event persistence.
 */
@Service
public class OrderService {

    private static final String AGGREGATE_TYPE_ORDER = "ORDER";
    private static final String EVENT_TYPE_ORDER_CREATED = "OrderCreated";
    private static final String OUTBOX_STATUS_PENDING = "PENDING";

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final OrderTotalCalculator orderTotalCalculator;

    public OrderService(
            OrderRepository orderRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            OrderTotalCalculator orderTotalCalculator) {
        this.orderRepository = orderRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.orderTotalCalculator = orderTotalCalculator;
    }

    /**
     * Creates a new customer order, computes the order total from its line items,
     * and atomically records an {@link OrderCreatedEvent} in the transactional outbox.
     */
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Order creation request must not be null");
        }

        Order order = new Order(
                request.customerId().trim(),
                request.restaurantId().trim(),
                request.deliveryLatitude(),
                request.deliveryLongitude(),
                request.deliveryAddress().trim());

        for (OrderItemRequest itemRequest : request.items()) {
            OrderItem item = new OrderItem(
                    itemRequest.menuItemId().trim(),
                    itemRequest.itemName().trim(),
                    itemRequest.quantity(),
                    itemRequest.unitPrice());
            order.addItem(item);
        }

        orderTotalCalculator.calculateAndApplyTotal(order);

        Order savedOrder = orderRepository.save(order);
        persistOrderCreatedOutboxEvent(savedOrder);

        return OrderResponse.from(savedOrder);
    }

    /**
     * Calculates the authoritative monetary total for the supplied order item requests.
     */
    public BigDecimal calculateOrderTotal(List<OrderItemRequest> items) {
        return orderTotalCalculator.calculateTotalFromRequests(items);
    }

    /**
     * Retrieves a single order and its line items by order identifier.
     */
    @Transactional(readOnly = true)
    public OrderResponse getOrderById(String orderId) {
        String normalizedOrderId = requireNonBlank(orderId, "Order ID");
        return orderRepository.findWithItemsById(normalizedOrderId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException(normalizedOrderId));
    }

    /**
     * Retrieves all orders for a customer, optionally filtered by lifecycle status, ordered newest first.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByCustomer(String customerId, OrderStatus status) {
        String normalizedCustomerId = requireNonBlank(customerId, "Customer ID");
        List<Order> orders = status == null
                ? orderRepository.findWithItemsByCustomerIdOrderByCreatedAtDesc(normalizedCustomerId)
                : orderRepository.findByCustomerIdAndStatusOrderByCreatedAtDesc(normalizedCustomerId, status);
        return orders.stream()
                .map(OrderResponse::from)
                .toList();
    }

    /**
     * Retrieves orders matching optional status, restaurant, and delivery partner filters, ordered newest first.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders(OrderStatus status, String restaurantId, String deliveryPartnerId) {
        String normalizedRestaurantId = normalizeOptionalFilter(restaurantId, "Restaurant ID");
        String normalizedPartnerId = normalizeOptionalFilter(deliveryPartnerId, "Delivery partner ID");

        List<Order> orders;
        if (normalizedRestaurantId != null) {
            orders = status != null
                    ? orderRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc(normalizedRestaurantId, status)
                    : orderRepository.findByRestaurantIdOrderByCreatedAtDesc(normalizedRestaurantId);
        } else if (normalizedPartnerId != null) {
            orders = status != null
                    ? orderRepository.findByDeliveryPartnerIdAndStatusOrderByCreatedAtDesc(normalizedPartnerId, status)
                    : orderRepository.findByDeliveryPartnerIdOrderByCreatedAtDesc(normalizedPartnerId);
        } else if (status != null) {
            orders = orderRepository.findByStatusOrderByCreatedAtDesc(status);
        } else {
            orders = orderRepository.findAllByOrderByCreatedAtDesc();
        }

        return orders.stream()
                .filter(order -> normalizedPartnerId == null
                        || normalizedPartnerId.equals(order.getDeliveryPartnerId()))
                .map(OrderResponse::from)
                .toList();
    }

    private String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.trim();
    }

    private String normalizeOptionalFilter(String value, String fieldName) {
        if (value == null) {
            return null;
        }
        return requireNonBlank(value, fieldName);
    }

    private void persistOrderCreatedOutboxEvent(Order order) {
        String eventId = UUID.randomUUID().toString();
        Instant timestamp = order.getCreatedAt() != null ? order.getCreatedAt() : Instant.now();

        List<OrderCreatedEvent.OrderItemPayload> itemPayloads = order.getItems().stream()
                .map(item -> new OrderCreatedEvent.OrderItemPayload(
                        item.getMenuItemId(),
                        item.getItemName(),
                        item.getQuantity(),
                        item.getUnitPrice()))
                .toList();

        OrderCreatedEvent event = new OrderCreatedEvent(
                eventId,
                EVENT_TYPE_ORDER_CREATED,
                order.getId(),
                order.getCustomerId(),
                order.getRestaurantId(),
                order.getTotalAmount(),
                itemPayloads,
                new OrderCreatedEvent.GeoPoint(
                        order.getDeliveryLatitude(),
                        order.getDeliveryLongitude()),
                timestamp);

        OutboxEvent outboxEvent = new OutboxEvent();
        outboxEvent.setId(eventId);
        outboxEvent.setAggregateType(AGGREGATE_TYPE_ORDER);
        outboxEvent.setAggregateId(order.getId());
        outboxEvent.setTopic(KafkaTopics.ORDER_CREATED);
        outboxEvent.setEventType(EVENT_TYPE_ORDER_CREATED);
        outboxEvent.setPayload(serializePayload(event));
        outboxEvent.setStatus(OUTBOX_STATUS_PENDING);

        outboxEventRepository.save(outboxEvent);
    }

    private String serializePayload(OrderCreatedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize OrderCreatedEvent payload", ex);
        }
    }
}
