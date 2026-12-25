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
import static org.mockito.ArgumentMatchers.eq;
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
        when(orderEventProducer.publishEvent(any(), any(), any(), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingEvents();

        verify(orderEventProducer).publishEvent(
                eq(KafkaTopics.ORDER_CREATED), eq("order-1"), eq(createdEvent), eq("evt-1"), eq("OrderCreated"));
        verify(orderEventProducer).publishEvent(
                eq(KafkaTopics.ORDER_STATUS_UPDATED), eq("order-1"), eq(statusEvent), eq("evt-2"), eq("OrderStatusUpdated"));

        assertThat(createdOutbox.getStatus()).isEqualTo("SENT");
        assertThat(createdOutbox.getSentAt()).isNotNull();
        assertThat(statusOutbox.getStatus()).isEqualTo("SENT");
        assertThat(statusOutbox.getSentAt()).isNotNull();
        verify(outboxEventRepository).save(createdOutbox);
        verify(outboxEventRepository).save(statusOutbox);
    }

    @Test
    void publishPendingEventsKeepsFailedEventsPendingAndContinuesBatch() throws Exception {
        OutboxEvent brokenOutbox = outboxRecord(
                "evt-bad", "order-bad", KafkaTopics.ORDER_CREATED, "OrderCreated", "{invalid-json");

        OrderStatusUpdatedEvent validEvent = new OrderStatusUpdatedEvent(
                "evt-ok",
                "OrderStatusUpdated",
                "order-ok",
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                "rest-1",
                null,
                Instant.parse("2026-12-25T10:10:00Z"));
        OutboxEvent validOutbox = outboxRecord(
                "evt-ok", "order-ok", KafkaTopics.ORDER_STATUS_UPDATED, "OrderStatusUpdated",
                objectMapper.writeValueAsString(validEvent));

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(brokenOutbox, validOutbox));
        when(orderEventProducer.publishEvent(any(), any(), any(), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingEvents();

        assertThat(brokenOutbox.getStatus()).isEqualTo("PENDING");
        assertThat(brokenOutbox.getSentAt()).isNull();
        verify(outboxEventRepository, never()).save(brokenOutbox);

        assertThat(validOutbox.getStatus()).isEqualTo("SENT");
        assertThat(validOutbox.getSentAt()).isNotNull();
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
