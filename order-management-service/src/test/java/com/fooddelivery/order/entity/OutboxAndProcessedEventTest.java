package com.fooddelivery.order.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxAndProcessedEventTest {

    @Test
    void outboxEventInitializesPendingDefaultsAndStoresFields() {
        OutboxEvent event = new OutboxEvent();
        assertThat(event.getStatus()).isEqualTo("PENDING");
        assertThat(event.getCreatedAt()).isNotNull();

        Instant sentAt = Instant.parse("2026-12-08T09:00:00Z");
        event.setId("evt-1");
        event.setAggregateType("ORDER");
        event.setAggregateId("order-1");
        event.setTopic("order-created");
        event.setEventType("OrderCreated");
        event.setPayload("{\"orderId\":\"order-1\"}");
        event.setStatus("SENT");
        event.setSentAt(sentAt);

        assertThat(event.getId()).isEqualTo("evt-1");
        assertThat(event.getAggregateType()).isEqualTo("ORDER");
        assertThat(event.getAggregateId()).isEqualTo("order-1");
        assertThat(event.getTopic()).isEqualTo("order-created");
        assertThat(event.getEventType()).isEqualTo("OrderCreated");
        assertThat(event.getPayload()).isEqualTo("{\"orderId\":\"order-1\"}");
        assertThat(event.getStatus()).isEqualTo("SENT");
        assertThat(event.getSentAt()).isEqualTo(sentAt);
    }

    @Test
    void processedEventAndCompositeIdImplementValueEquality() {
        ProcessedEvent processed = new ProcessedEvent("evt-100", "order-service-group");
        assertThat(processed.getEventId()).isEqualTo("evt-100");
        assertThat(processed.getConsumerGroup()).isEqualTo("order-service-group");
        assertThat(processed.getProcessedAt()).isNotNull();

        ProcessedEventId id1 = new ProcessedEventId("evt-100", "order-service-group");
        ProcessedEventId id2 = new ProcessedEventId("evt-100", "order-service-group");
        ProcessedEventId different = new ProcessedEventId("evt-101", "order-service-group");

        assertThat(id1).isEqualTo(id2);
        assertThat(id1.hashCode()).isEqualTo(id2.hashCode());
        assertThat(id1).isNotEqualTo(different);
        assertThat(id1).isNotEqualTo("not-an-id");
    }
}
