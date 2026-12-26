package com.fooddelivery.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.common.serialization.EventObjectMapperFactory;
import com.fooddelivery.common.serialization.EventSerializationException;
import com.fooddelivery.common.serialization.EventSerializer;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private EventSerializer eventSerializer;
    private OrderTotalCalculator orderTotalCalculator;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        objectMapper = EventObjectMapperFactory.create();
        eventSerializer = new EventSerializer(objectMapper);
        orderTotalCalculator = new OrderTotalCalculator();
        orderService = new OrderService(
                orderRepository,
                orderStatusHistoryRepository,
                outboxEventRepository,
                eventSerializer,
                orderTotalCalculator);
    }

    @Test
    void createOrderPersistsOrderItemsAndOrderCreatedOutboxEvent() throws Exception {
        CreateOrderRequest request = new CreateOrderRequest(
                " cust-101 ",
                " rest-202 ",
                6.9271,
                79.8612,
                " 123 Galle Road, Colombo ",
                List.of(
                        new OrderItemRequest(" menu-1 ", " Classic Burger ", 2, new BigDecimal("12.50")),
                        new OrderItemRequest("menu-2", "Iced Tea", 3, new BigDecimal("3.20"))
                ));

        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            Instant now = Instant.parse("2026-12-01T10:30:00Z");
            order.setCreatedAt(now);
            order.setUpdatedAt(now);
            return order;
        });
        when(outboxEventRepository.save(any(OutboxEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse response = orderService.createOrder(request);

        assertThat(response.id()).isNotBlank();
        assertThat(response.customerId()).isEqualTo("cust-101");
        assertThat(response.restaurantId()).isEqualTo("rest-202");
        assertThat(response.status()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(response.totalAmount()).isEqualByComparingTo("34.60");
        assertThat(response.deliveryLatitude()).isEqualTo(6.9271);
        assertThat(response.deliveryLongitude()).isEqualTo(79.8612);
        assertThat(response.deliveryAddress()).isEqualTo("123 Galle Road, Colombo");
        assertThat(response.items()).hasSize(2);
        assertThat(response.items().get(0).subtotal()).isEqualByComparingTo("25.00");
        assertThat(response.items().get(1).subtotal()).isEqualByComparingTo("9.60");

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(orderCaptor.capture());
        Order savedOrder = orderCaptor.getValue();
        assertThat(savedOrder.getItems())
                .allSatisfy(item -> assertThat(item.getOrder()).isSameAs(savedOrder));

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        OutboxEvent outboxEvent = outboxCaptor.getValue();
        assertThat(outboxEvent.getAggregateType()).isEqualTo("ORDER");
        assertThat(outboxEvent.getAggregateId()).isEqualTo(response.id());
        assertThat(outboxEvent.getTopic()).isEqualTo(KafkaTopics.ORDER_CREATED);
        assertThat(outboxEvent.getEventType()).isEqualTo("OrderCreated");
        assertThat(outboxEvent.getStatus()).isEqualTo("PENDING");

        OrderCreatedEvent publishedEvent = objectMapper.readValue(
                outboxEvent.getPayload(), OrderCreatedEvent.class);
        assertThat(publishedEvent.eventId()).isEqualTo(outboxEvent.getId());
        assertThat(publishedEvent.eventType()).isEqualTo("OrderCreated");
        assertThat(publishedEvent.orderId()).isEqualTo(response.id());
        assertThat(publishedEvent.customerId()).isEqualTo("cust-101");
        assertThat(publishedEvent.restaurantId()).isEqualTo("rest-202");
        assertThat(publishedEvent.totalAmount()).isEqualByComparingTo("34.60");
        assertThat(publishedEvent.deliveryLocation().latitude()).isEqualTo(6.9271);
        assertThat(publishedEvent.deliveryLocation().longitude()).isEqualTo(79.8612);
        assertThat(publishedEvent.items()).hasSize(2);

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository).save(historyCaptor.capture());
        OrderStatusHistory initialHistory = historyCaptor.getValue();
        assertThat(initialHistory.getOrder()).isSameAs(savedOrder);
        assertThat(initialHistory.getFromStatus()).isNull();
        assertThat(initialHistory.getToStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(initialHistory.getChangedBy()).isEqualTo("cust-101");
        assertThat(initialHistory.getReason()).isEqualTo("Order placed");
    }

    @Test
    void createOrderRejectsNullRequest() {
        assertThatThrownBy(() -> orderService.createOrder(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");

        verifyNoInteractions(orderRepository, orderStatusHistoryRepository, outboxEventRepository);
    }

    @Test
    void createOrderThrowsIllegalStateExceptionWhenOutboxSerializationFails() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        OrderService serviceWithFailingMapper = new OrderService(
                orderRepository,
                orderStatusHistoryRepository,
                outboxEventRepository,
                new EventSerializer(failingMapper),
                orderTotalCalculator);

        CreateOrderRequest request = new CreateOrderRequest(
                "cust-1",
                "rest-1",
                6.9,
                79.8,
                "Colombo",
                List.of(new OrderItemRequest("m-1", "Burger", 1, new BigDecimal("10.00"))));

        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(failingMapper.writeValueAsString(any()))
                .thenThrow(new JsonProcessingException("Serialization error") {});

        assertThatThrownBy(() -> serviceWithFailingMapper.createOrder(request))
                .isInstanceOf(EventSerializationException.class)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OrderCreatedEvent");

        verifyNoInteractions(outboxEventRepository);
    }

    @Test
    void getOrderByIdReturnsOrderResponseWhenFound() {
        Order order = createPersistedOrder("order-101", "cust-101", "rest-202", "partner-1", OrderStatus.PREPARING);
        when(orderRepository.findWithItemsById("order-101")).thenReturn(Optional.of(order));

        OrderResponse response = orderService.getOrderById(" order-101 ");

        assertThat(response.id()).isEqualTo("order-101");
        assertThat(response.status()).isEqualTo(OrderStatus.PREPARING);
        assertThat(response.items()).hasSize(1);
        assertThat(response.totalAmount()).isEqualByComparingTo("20.00");
        verify(orderRepository).findWithItemsById("order-101");
    }

    @Test
    void getOrderByIdThrowsNotFoundOrBadRequestForMissingOrBlankId() {
        when(orderRepository.findWithItemsById("missing-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.getOrderById("missing-id"))
                .isInstanceOf(OrderNotFoundException.class)
                .hasMessageContaining("missing-id");

        assertThatThrownBy(() -> orderService.getOrderById("  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Order ID");
    }

    @Test
    void getOrdersByCustomerSupportsAllAndStatusFilteredQueries() {
        Order placed = createPersistedOrder("order-1", "cust-101", "rest-1", null, OrderStatus.ORDER_PLACED);
        Order preparing = createPersistedOrder("order-2", "cust-101", "rest-2", null, OrderStatus.PREPARING);

        when(orderRepository.findWithItemsByCustomerIdOrderByCreatedAtDesc("cust-101"))
                .thenReturn(List.of(preparing, placed));
        when(orderRepository.findByCustomerIdAndStatusOrderByCreatedAtDesc("cust-101", OrderStatus.PREPARING))
                .thenReturn(List.of(preparing));

        List<OrderResponse> allOrders = orderService.getOrdersByCustomer(" cust-101 ", null);
        List<OrderResponse> filteredOrders = orderService.getOrdersByCustomer("cust-101", OrderStatus.PREPARING);

        assertThat(allOrders).extracting(OrderResponse::id).containsExactly("order-2", "order-1");
        assertThat(filteredOrders).extracting(OrderResponse::id).containsExactly("order-2");
    }

    @Test
    void getOrdersAppliesOptionalFiltersCleanly() {
        Order o1 = createPersistedOrder("order-1", "cust-1", "rest-1", "partner-1", OrderStatus.PICKED_UP);
        Order o2 = createPersistedOrder("order-2", "cust-2", "rest-1", "partner-2", OrderStatus.PICKED_UP);

        when(orderRepository.findByRestaurantIdAndStatusOrderByCreatedAtDesc("rest-1", OrderStatus.PICKED_UP))
                .thenReturn(List.of(o1, o2));
        when(orderRepository.findByDeliveryPartnerIdOrderByCreatedAtDesc("partner-2"))
                .thenReturn(List.of(o2));
        when(orderRepository.findByStatusOrderByCreatedAtDesc(OrderStatus.ORDER_PLACED))
                .thenReturn(List.of());
        when(orderRepository.findAllByOrderByCreatedAtDesc())
                .thenReturn(List.of(o1, o2));

        assertThat(orderService.getOrders(OrderStatus.PICKED_UP, " rest-1 ", " partner-1 "))
                .extracting(OrderResponse::id)
                .containsExactly("order-1");
        assertThat(orderService.getOrders(null, null, "partner-2"))
                .extracting(OrderResponse::id)
                .containsExactly("order-2");
        assertThat(orderService.getOrders(OrderStatus.ORDER_PLACED, null, null)).isEmpty();
        assertThat(orderService.getOrders(null, null, null)).hasSize(2);

        assertThatThrownBy(() -> orderService.getOrders(null, "  ", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Restaurant ID");
    }

    @Test
    void calculateOrderTotalDelegatesToCalculator() {
        BigDecimal total = orderService.calculateOrderTotal(List.of(
                new OrderItemRequest("m-1", "Noodles", 2, new BigDecimal("8.75")),
                new OrderItemRequest("m-2", "Spring Roll", 3, new BigDecimal("2.50"))
        ));

        assertThat(total).isEqualByComparingTo("25.00");
    }

    @Test
    void createOrderStopsBeforePersistenceWhenPriceNegativeAndValidatesQueryFilters() {
        CreateOrderRequest invalidPriceRequest = new CreateOrderRequest(
                "cust-1",
                "rest-1",
                6.9271,
                79.8612,
                "Colombo",
                List.of(new OrderItemRequest("m-1", "Burger", 1, new BigDecimal("-5.00"))));

        assertThatThrownBy(() -> orderService.createOrder(invalidPriceRequest))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(orderRepository, outboxEventRepository);

        assertThatThrownBy(() -> orderService.getOrdersByCustomer("  ", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Customer ID");

        assertThatThrownBy(() -> orderService.getOrders(null, null, "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Delivery partner ID");

        Order restaurantOrder = createPersistedOrder("order-9", "cust-9", "rest-9", null, OrderStatus.ORDER_PLACED);
        Order partnerOrder = createPersistedOrder("order-10", "cust-10", "rest-10", "partner-10", OrderStatus.PICKED_UP);

        when(orderRepository.findByRestaurantIdOrderByCreatedAtDesc("rest-9"))
                .thenReturn(List.of(restaurantOrder));
        when(orderRepository.findByDeliveryPartnerIdAndStatusOrderByCreatedAtDesc("partner-10", OrderStatus.PICKED_UP))
                .thenReturn(List.of(partnerOrder));

        assertThat(orderService.getOrders(null, "rest-9", null))
                .extracting(OrderResponse::id)
                .containsExactly("order-9");
        assertThat(orderService.getOrders(OrderStatus.PICKED_UP, null, "partner-10"))
                .extracting(OrderResponse::id)
                .containsExactly("order-10");
    }

    @Test
    void updateOrderStatusTransitionsOrderRecordsHistoryAndOutboxEvent() throws Exception {
        Order order = createPersistedOrder("order-101", "cust-101", "rest-202", null, OrderStatus.READY_FOR_PICKUP);
        when(orderRepository.findWithItemsById("order-101")).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(orderStatusHistoryRepository.save(any(OrderStatusHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxEventRepository.save(any(OutboxEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateOrderStatusRequest request = new UpdateOrderStatusRequest(
                OrderStatus.DELIVERY_PARTNER_ASSIGNED,
                " matching-service ",
                " Assigned nearest rider ",
                " partner-42 ");

        OrderResponse response = orderService.updateOrderStatus(" order-101 ", request);

        assertThat(response.status()).isEqualTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        assertThat(response.deliveryPartnerId()).isEqualTo("partner-42");

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository).save(historyCaptor.capture());
        OrderStatusHistory history = historyCaptor.getValue();
        assertThat(history.getFromStatus()).isEqualTo(OrderStatus.READY_FOR_PICKUP);
        assertThat(history.getToStatus()).isEqualTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        assertThat(history.getChangedBy()).isEqualTo("matching-service");
        assertThat(history.getReason()).isEqualTo("Assigned nearest rider");

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        OutboxEvent outboxEvent = outboxCaptor.getValue();
        assertThat(outboxEvent.getTopic()).isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED);
        assertThat(outboxEvent.getEventType()).isEqualTo("OrderStatusUpdated");
        assertThat(outboxEvent.getAggregateId()).isEqualTo("order-101");

        OrderStatusUpdatedEvent published = objectMapper.readValue(
                outboxEvent.getPayload(), OrderStatusUpdatedEvent.class);
        assertThat(published.eventId()).isEqualTo(outboxEvent.getId());
        assertThat(published.orderId()).isEqualTo("order-101");
        assertThat(published.previousStatus()).isEqualTo(OrderStatus.READY_FOR_PICKUP);
        assertThat(published.newStatus()).isEqualTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        assertThat(published.actorType()).isEqualTo("matching-service");
        assertThat(published.reason()).isEqualTo("Assigned nearest rider");
    }

    @Test
    void updateOrderStatusRejectsInvalidTransitionMissingOrderAndInvalidArguments() {
        Order placed = createPersistedOrder("order-101", "cust-101", "rest-202", null, OrderStatus.ORDER_PLACED);
        when(orderRepository.findWithItemsById("order-101")).thenReturn(Optional.of(placed));
        when(orderRepository.findWithItemsById("missing-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.updateOrderStatus(
                "order-101",
                new UpdateOrderStatusRequest(OrderStatus.DELIVERED, "system", null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ORDER_PLACED")
                .hasMessageContaining("DELIVERED");

        assertThatThrownBy(() -> orderService.updateOrderStatus(
                "missing-1",
                new UpdateOrderStatusRequest(OrderStatus.RESTAURANT_ACCEPTED, "rest-202", null, null)))
                .isInstanceOf(OrderNotFoundException.class);

        assertThatThrownBy(() -> orderService.updateOrderStatus("order-101", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> orderService.updateOrderStatus(
                "order-101",
                new UpdateOrderStatusRequest(OrderStatus.DELIVERY_PARTNER_ASSIGNED, "matching", null, "  ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Delivery partner ID");

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(orderStatusHistoryRepository, outboxEventRepository);
    }

    @Test
    void cancelOrderCancelsEligibleOrderAndRejectsNonCancellableOrder() throws Exception {
        Order placed = createPersistedOrder("order-101", "cust-101", "rest-202", null, OrderStatus.ORDER_PLACED);
        when(orderRepository.findWithItemsById("order-101")).thenReturn(Optional.of(placed));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(orderStatusHistoryRepository.save(any(OrderStatusHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxEventRepository.save(any(OutboxEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse cancelled = orderService.cancelOrder(
                "order-101",
                new CancelOrderRequest(" cust-101 ", "   "));

        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getFromStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(historyCaptor.getValue().getToStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(historyCaptor.getValue().getChangedBy()).isEqualTo("cust-101");
        assertThat(historyCaptor.getValue().getReason()).isNull();

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        OrderStatusUpdatedEvent event = objectMapper.readValue(
                outboxCaptor.getValue().getPayload(), OrderStatusUpdatedEvent.class);
        assertThat(event.previousStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(event.newStatus()).isEqualTo(OrderStatus.CANCELLED);

        Order pickedUp = createPersistedOrder("order-202", "cust-101", "rest-202", "p-1", OrderStatus.PICKED_UP);
        when(orderRepository.findWithItemsById("order-202")).thenReturn(Optional.of(pickedUp));

        assertThatThrownBy(() -> orderService.cancelOrder(
                "order-202",
                new CancelOrderRequest("cust-101", "Too late")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PICKED_UP");
    }

    @Test
    void cancelOrderWithReasonTrimsFieldsAndPreservesPreviousStatusAcrossCancellableStates() throws Exception {
        for (OrderStatus status : List.of(
                OrderStatus.RESTAURANT_ACCEPTED,
                OrderStatus.PREPARING,
                OrderStatus.READY_FOR_PICKUP,
                OrderStatus.DELIVERY_PARTNER_ASSIGNED)) {
            String orderId = "order-" + status.name();
            String partnerId = status == OrderStatus.DELIVERY_PARTNER_ASSIGNED ? "partner-9" : null;
            Order order = createPersistedOrder(orderId, "cust-101", "rest-202", partnerId, status);
            when(orderRepository.findWithItemsById(orderId)).thenReturn(Optional.of(order));
            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(orderStatusHistoryRepository.save(any(OrderStatusHistory.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(outboxEventRepository.save(any(OutboxEvent.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            OrderResponse response = orderService.cancelOrder(
                    " " + orderId + " ",
                    new CancelOrderRequest(" cust-101 ", " Restaurant closed early "));

            assertThat(response.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(response.deliveryPartnerId()).isEqualTo(partnerId);
        }

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository, org.mockito.Mockito.times(4)).save(historyCaptor.capture());
        assertThat(historyCaptor.getAllValues())
                .allSatisfy(h -> {
                    assertThat(h.getToStatus()).isEqualTo(OrderStatus.CANCELLED);
                    assertThat(h.getChangedBy()).isEqualTo("cust-101");
                    assertThat(h.getReason()).isEqualTo("Restaurant closed early");
                });

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, org.mockito.Mockito.times(4)).save(outboxCaptor.capture());
        OrderStatusUpdatedEvent lastEvent = objectMapper.readValue(
                outboxCaptor.getAllValues().get(3).getPayload(), OrderStatusUpdatedEvent.class);
        assertThat(lastEvent.previousStatus()).isEqualTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        assertThat(lastEvent.newStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(lastEvent.actorType()).isEqualTo("cust-101");
        assertThat(lastEvent.reason()).isEqualTo("Restaurant closed early");
    }

    @Test
    void cancelOrderRejectsMissingOrderInvalidArgumentsAndTerminalStatuses() {
        when(orderRepository.findWithItemsById("missing-order")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.cancelOrder(
                "missing-order",
                new CancelOrderRequest("cust-101", "Changed mind")))
                .isInstanceOf(OrderNotFoundException.class);

        assertThatThrownBy(() -> orderService.cancelOrder("  ", new CancelOrderRequest("cust-101", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Order ID");
        assertThatThrownBy(() -> orderService.cancelOrder("order-1", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");
        assertThatThrownBy(() -> orderService.cancelOrder("order-1", new CancelOrderRequest("  ", "reason")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cancelled-by actor");

        for (OrderStatus nonCancellable : List.of(
                OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.DELIVERED,
                OrderStatus.REJECTED,
                OrderStatus.CANCELLED)) {
            String orderId = "order-" + nonCancellable.name();
            Order order = createPersistedOrder(orderId, "cust-101", "rest-202", "p-1", nonCancellable);
            when(orderRepository.findWithItemsById(orderId)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancelOrder(
                    orderId,
                    new CancelOrderRequest("cust-101", "Too late")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(nonCancellable.name());
        }

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(orderStatusHistoryRepository, outboxEventRepository);
    }

    @Test
    void getOrderStatusHistoryReturnsEntriesWhenOrderExistsAndThrowsWhenMissing() {
        Order order = createPersistedOrder("order-101", "cust-101", "rest-202", null, OrderStatus.PREPARING);
        OrderStatusHistory first = new OrderStatusHistory(
                order, null, OrderStatus.ORDER_PLACED, "cust-101", "Order placed");
        first.setId(1L);
        OrderStatusHistory second = new OrderStatusHistory(
                order, OrderStatus.ORDER_PLACED, OrderStatus.RESTAURANT_ACCEPTED, "rest-202", "Confirmed");
        second.setId(2L);

        when(orderRepository.existsById("order-101")).thenReturn(true);
        when(orderStatusHistoryRepository.findByOrderIdOrderByChangedAtAscIdAsc("order-101"))
                .thenReturn(List.of(first, second));
        when(orderRepository.existsById("missing-order")).thenReturn(false);

        List<OrderStatusHistoryResponse> history = orderService.getOrderStatusHistory(" order-101 ");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).fromStatus()).isNull();
        assertThat(history.get(0).toStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(history.get(1).fromStatus()).isEqualTo(OrderStatus.ORDER_PLACED);
        assertThat(history.get(1).toStatus()).isEqualTo(OrderStatus.RESTAURANT_ACCEPTED);

        assertThatThrownBy(() -> orderService.getOrderStatusHistory("missing-order"))
                .isInstanceOf(OrderNotFoundException.class);
    }

    private Order createPersistedOrder(
            String orderId,
            String customerId,
            String restaurantId,
            String deliveryPartnerId,
            OrderStatus status) {
        Order order = new Order(customerId, restaurantId, 6.9271, 79.8612, "123 Galle Road");
        order.setId(orderId);
        order.setDeliveryPartnerId(deliveryPartnerId);
        order.setStatus(status);
        Instant now = Instant.parse("2026-12-03T09:00:00Z");
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        OrderItem item = new OrderItem("menu-1", "Burger", 2, new BigDecimal("10.00"));
        item.setId(1L);
        order.addItem(item);
        return order;
    }
}
