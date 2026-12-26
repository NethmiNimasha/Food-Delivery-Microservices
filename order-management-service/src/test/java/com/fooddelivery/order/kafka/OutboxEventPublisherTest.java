package com.fooddelivery.order.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.order.entity.OutboxEvent;
import com.fooddelivery.order.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private OrderEventProducer orderEventProducer;

    private ObjectMapper objectMapper;
    private OutboxEventPublisher publisher;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        publisher = new OutboxEventPublisher(outboxEventRepository, orderEventProducer, objectMapper, 5000L);
    }

    @Test
    void publishPendingEventsDispatchesTypedEventsAndMarksSent() throws Exception {
        OrderCreatedEvent createdEvent = new OrderCreatedEvent(
                "evt-1",
                "OrderCreated",
                "order-1",
                "cust-1",
                "rest-1",
                new BigDecimal("19.50"),
                List.of(new OrderCreatedEvent.OrderItemPayload("m-1", "Pasta", 1, new BigDecimal("19.50"))),
                new OrderCreatedEvent.GeoPoint(6.9271, 79.8612),
                Instant.parse("2026-12-25T10:00:00Z"));
        OutboxEvent createdOutbox = outboxRecord(
                "evt-1", "order-1", KafkaTopics.ORDER_CREATED, "OrderCreated",
                objectMapper.writeValueAsString(createdEvent));

        OrderStatusUpdatedEvent statusEvent = new OrderStatusUpdatedEvent(
                "evt-2",
                "OrderStatusUpdated",
                "order-1",
                OrderStatus.ORDER_PLACED,
                OrderStatus.CANCELLED,
                "cust-1",
                "Cancelled by user",
                Instant.parse("2026-12-25T10:02:00Z"));
        OutboxEvent statusOutbox = outboxRecord(
                "evt-2", "order-1", KafkaTopics.ORDER_STATUS_UPDATED, "OrderStatusUpdated",
                objectMapper.writeValueAsString(statusEvent));

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(createdOutbox, statusOutbox));
        when(orderEventProducer.publishOrderCreated(any(OrderCreatedEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(orderEventProducer.publishOrderStatusUpdated(any(OrderStatusUpdatedEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingEvents();

        verify(orderEventProducer).publishOrderCreated(createdEvent);
        verify(orderEventProducer).publishOrderStatusUpdated(statusEvent);

        assertThat(createdOutbox.getStatus()).isEqualTo("SENT");
        assertThat(createdOutbox.getSentAt()).isNotNull();
        assertThat(statusOutbox.getStatus()).isEqualTo("SENT");
        assertThat(statusOutbox.getSentAt()).isNotNull();
        verify(outboxEventRepository).save(createdOutbox);
        verify(outboxEventRepository).save(statusOutbox);
    }

    @Test
    void publishPendingEventsPreservesPerOrderOrderingOnFailureAndContinuesOtherOrders() throws Exception {
        OutboxEvent brokenOrderCreated = outboxRecord(
                "evt-bad", "order-bad", KafkaTopics.ORDER_CREATED, "OrderCreated", "{invalid-json");

        OrderStatusUpdatedEvent blockedFollowUp = new OrderStatusUpdatedEvent(
                "evt-blocked",
                "OrderStatusUpdated",
                "order-bad",
                OrderStatus.ORDER_PLACED,
                OrderStatus.CANCELLED,
                "cust-bad",
                "Cancelled",
                Instant.parse("2026-12-25T10:05:00Z"));
        OutboxEvent blockedOutbox = outboxRecord(
                "evt-blocked", "order-bad", KafkaTopics.ORDER_STATUS_UPDATED, "OrderStatusUpdated",
                objectMapper.writeValueAsString(blockedFollowUp));

        OrderCreatedEvent otherOrderEvent = new OrderCreatedEvent(
                "evt-ok",
                "OrderCreated",
                "order-ok",
                "cust-ok",
                "rest-1",
                new BigDecimal("15.00"),
                List.of(new OrderCreatedEvent.OrderItemPayload("m-1", "Salad", 1, new BigDecimal("15.00"))),
                new OrderCreatedEvent.GeoPoint(6.9271, 79.8612),
                Instant.parse("2026-12-25T10:10:00Z"));
        OutboxEvent validOutbox = outboxRecord(
                "evt-ok", "order-ok", KafkaTopics.ORDER_CREATED, "OrderCreated",
                objectMapper.writeValueAsString(otherOrderEvent));

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(brokenOrderCreated, blockedOutbox, validOutbox));
        when(orderEventProducer.publishOrderCreated(any(OrderCreatedEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingEvents();

        assertThat(brokenOrderCreated.getStatus()).isEqualTo("PENDING");
        assertThat(brokenOrderCreated.getSentAt()).isNull();
        assertThat(blockedOutbox.getStatus()).isEqualTo("PENDING");
        assertThat(blockedOutbox.getSentAt()).isNull();
        verify(orderEventProducer, never()).publishOrderStatusUpdated(any());
        verify(outboxEventRepository, never()).save(brokenOrderCreated);
        verify(outboxEventRepository, never()).save(blockedOutbox);

        assertThat(validOutbox.getStatus()).isEqualTo("SENT");
        assertThat(validOutbox.getSentAt()).isNotNull();
        verify(orderEventProducer).publishOrderCreated(otherOrderEvent);
        verify(outboxEventRepository).save(validOutbox);
    }

    @Test
    void publishPendingEventsSkipsWhenNothingPending() {
        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of());

        publisher.publishPendingEvents();

        verifyNoInteractions(orderEventProducer);
        verify(outboxEventRepository, never()).save(any());
    }

    private OutboxEvent outboxRecord(String id, String aggregateId, String topic, String eventType, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.setId(id);
        event.setAggregateType("ORDER");
        event.setAggregateId(aggregateId);
        event.setTopic(topic);
        event.setEventType(eventType);
        event.setPayload(payload);
        event.setStatus("PENDING");
        return event;
    }
}
