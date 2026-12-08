package com.fooddelivery.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private OrderTotalCalculator orderTotalCalculator;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        orderTotalCalculator = new OrderTotalCalculator();
        orderService = new OrderService(
                orderRepository, outboxEventRepository, objectMapper, orderTotalCalculator);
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
    }

    @Test
    void createOrderRejectsNullRequest() {
        assertThatThrownBy(() -> orderService.createOrder(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");

        verifyNoInteractions(orderRepository, outboxEventRepository);
    }

    @Test
    void createOrderThrowsIllegalStateExceptionWhenOutboxSerializationFails() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        OrderService serviceWithFailingMapper = new OrderService(
                orderRepository, outboxEventRepository, failingMapper, orderTotalCalculator);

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
