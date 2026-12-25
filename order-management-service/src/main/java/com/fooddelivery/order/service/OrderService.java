package com.fooddelivery.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.order.dto.CancelOrderRequest;
import com.fooddelivery.order.dto.CreateOrderRequest;
import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.dto.OrderResponse;
import com.fooddelivery.order.dto.OrderStatusHistoryResponse;
import com.fooddelivery.order.dto.UpdateOrderStatusRequest;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderItem;
import com.fooddelivery.order.entity.OrderStatusHistory;
import com.fooddelivery.order.entity.OutboxEvent;
import com.fooddelivery.order.exception.OrderNotFoundException;
import com.fooddelivery.order.repository.OrderRepository;
import com.fooddelivery.order.repository.OrderStatusHistoryRepository;
import com.fooddelivery.order.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Application service orchestrating customer order operations, lifecycle status transitions,
 * total calculation, and transactional outbox event persistence.
 */
@Service
public class OrderService {

    private static final String AGGREGATE_TYPE_ORDER = "ORDER";
    private static final String EVENT_TYPE_ORDER_CREATED = "OrderCreated";
    private static final String EVENT_TYPE_ORDER_STATUS_UPDATED = "OrderStatusUpdated";
    private static final String OUTBOX_STATUS_PENDING = "PENDING";
    private static final String INITIAL_ORDER_REASON = "Order placed";

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final OrderTotalCalculator orderTotalCalculator;

    public OrderService(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository orderStatusHistoryRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            OrderTotalCalculator orderTotalCalculator) {
        this.orderRepository = orderRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.orderTotalCalculator = orderTotalCalculator;
    }

    /**
     * Creates a new customer order, computes the order total from its line items,
     * records the initial status history entry, and atomically records an
     * {@link OrderCreatedEvent} in the transactional outbox.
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
        recordStatusHistory(
                savedOrder,
                null,
                savedOrder.getStatus(),
                savedOrder.getCustomerId(),
                INITIAL_ORDER_REASON);
        persistOrderCreatedOutboxEvent(savedOrder);

        return OrderResponse.from(savedOrder);
    }

    /**
     * Transitions an existing order to a validated target lifecycle status, records an immutable
     * status history entry, and publishes an {@link OrderStatusUpdatedEvent} via the outbox.
     */
    @Transactional
    public OrderResponse updateOrderStatus(String orderId, UpdateOrderStatusRequest request) {
        String normalizedOrderId = requireNonBlank(orderId, "Order ID");
        if (request == null) {
            throw new IllegalArgumentException("Order status update request must not be null");
        }
        if (request.status() == null) {
            throw new IllegalArgumentException("Target order status must not be null");
        }
        String normalizedChangedBy = requireNonBlank(request.changedBy(), "Changed-by actor");
        String normalizedReason = normalizeOptionalText(request.reason());
        String normalizedPartnerId = request.status() == OrderStatus.DELIVERY_PARTNER_ASSIGNED
                ? requireNonBlank(request.deliveryPartnerId(), "Delivery partner ID")
                : null;

        return transitionOrderStatus(
                normalizedOrderId,
                request.status(),
                normalizedChangedBy,
                normalizedReason,
                normalizedPartnerId);
    }

    /**
     * Cancels an eligible order, records the cancellation in status history, and publishes
     * an {@link OrderStatusUpdatedEvent} via the outbox.
     */
    @Transactional
    public OrderResponse cancelOrder(String orderId, CancelOrderRequest request) {
        String normalizedOrderId = requireNonBlank(orderId, "Order ID");
        if (request == null) {
            throw new IllegalArgumentException("Cancel order request must not be null");
        }
        String normalizedCancelledBy = requireNonBlank(request.cancelledBy(), "Cancelled-by actor");
        String normalizedReason = normalizeOptionalText(request.reason());

        return transitionOrderStatus(
                normalizedOrderId,
                OrderStatus.CANCELLED,
                normalizedCancelledBy,
                normalizedReason,
                null);
    }

    /**
     * Retrieves the chronological status transition audit history for an order.
     */
    @Transactional(readOnly = true)
    public List<OrderStatusHistoryResponse> getOrderStatusHistory(String orderId) {
        String normalizedOrderId = requireNonBlank(orderId, "Order ID");
        if (!orderRepository.existsById(normalizedOrderId)) {
            throw new OrderNotFoundException(normalizedOrderId);
        }
        return orderStatusHistoryRepository.findByOrderIdOrderByChangedAtAscIdAsc(normalizedOrderId).stream()
                .map(OrderStatusHistoryResponse::from)
                .toList();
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

    private OrderResponse transitionOrderStatus(
            String orderId,
            OrderStatus targetStatus,
            String changedBy,
            String reason,
            String deliveryPartnerId) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        OrderStatus previousStatus = order.getStatus();
        if (targetStatus == OrderStatus.DELIVERY_PARTNER_ASSIGNED) {
            order.assignDeliveryPartner(deliveryPartnerId);
        } else if (targetStatus == OrderStatus.CANCELLED) {
            order.cancel();
        } else {
            order.transitionTo(targetStatus);
        }

        Order updatedOrder = orderRepository.save(order);
        OrderStatusHistory history = recordStatusHistory(
                updatedOrder,
                previousStatus,
                updatedOrder.getStatus(),
                changedBy,
                reason);
        Instant eventTimestamp = updatedOrder.getUpdatedAt() != null
                ? updatedOrder.getUpdatedAt()
                : history.getChangedAt();
        persistOrderStatusUpdatedOutboxEvent(updatedOrder, previousStatus, changedBy, reason, eventTimestamp);

        return OrderResponse.from(updatedOrder);
    }

    private OrderStatusHistory recordStatusHistory(
            Order order,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            String changedBy,
            String reason) {
        OrderStatusHistory history = new OrderStatusHistory(order, fromStatus, toStatus, changedBy, reason);
        OrderStatusHistory saved = orderStatusHistoryRepository.save(history);
        return saved != null ? saved : history;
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

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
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

        saveOutboxEvent(eventId, order.getId(), KafkaTopics.ORDER_CREATED, EVENT_TYPE_ORDER_CREATED, event);
    }

    private void persistOrderStatusUpdatedOutboxEvent(
            Order order,
            OrderStatus previousStatus,
            String actorType,
            String reason,
            Instant timestamp) {
        String eventId = UUID.randomUUID().toString();
        OrderStatusUpdatedEvent event = new OrderStatusUpdatedEvent(
                eventId,
                EVENT_TYPE_ORDER_STATUS_UPDATED,
                order.getId(),
                previousStatus,
                order.getStatus(),
                actorType,
                reason,
                timestamp != null ? timestamp : Instant.now());

        saveOutboxEvent(
                eventId,
                order.getId(),
                KafkaTopics.ORDER_STATUS_UPDATED,
                EVENT_TYPE_ORDER_STATUS_UPDATED,
                event);
    }

    private void saveOutboxEvent(
            String eventId,
            String orderId,
            String topic,
            String eventType,
            Object event) {
        OutboxEvent outboxEvent = new OutboxEvent();
        outboxEvent.setId(eventId);
        outboxEvent.setAggregateType(AGGREGATE_TYPE_ORDER);
        outboxEvent.setAggregateId(orderId);
        outboxEvent.setTopic(topic);
        outboxEvent.setEventType(eventType);
        outboxEvent.setPayload(serializePayload(event));
        outboxEvent.setStatus(OUTBOX_STATUS_PENDING);

        outboxEventRepository.save(outboxEvent);
    }

    private String serializePayload(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Failed to serialize " + event.getClass().getSimpleName() + " payload",
                    ex);
        }
    }
}
