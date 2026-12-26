package com.fooddelivery.order.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.order.entity.OutboxEvent;
import com.fooddelivery.order.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Periodically polls pending outbox records and publishes them reliably to Kafka.
 */
@Component
public class OutboxEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxEventPublisher.class);
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_SENT = "SENT";
    private static final String EVENT_TYPE_ORDER_CREATED = "OrderCreated";
    private static final String EVENT_TYPE_ORDER_STATUS_UPDATED = "OrderStatusUpdated";

    private final OutboxEventRepository outboxEventRepository;
    private final OrderEventProducer orderEventProducer;
    private final ObjectMapper objectMapper;
    private final long sendTimeoutMs;

    public OutboxEventPublisher(
            OutboxEventRepository outboxEventRepository,
            OrderEventProducer orderEventProducer,
            ObjectMapper objectMapper,
            @Value("${order.outbox.send-timeout-ms:10000}") long sendTimeoutMs) {
        this.outboxEventRepository = outboxEventRepository;
        this.orderEventProducer = orderEventProducer;
        this.objectMapper = objectMapper;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    /**
     * Fetches up to 50 pending outbox events in creation order and publishes each to Kafka.
     * Each record is saved immediately upon broker acknowledgement so partial batch failures
     * do not roll back already-published events.
     */
    @Scheduled(fixedDelayString = "${order.outbox.poll-interval-ms:2000}")
    public void publishPendingEvents() {
        List<OutboxEvent> pendingEvents = outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(STATUS_PENDING);
        if (pendingEvents.isEmpty()) {
            return;
        }

        Set<String> failedAggregateIds = new HashSet<>();
        for (OutboxEvent outboxEvent : pendingEvents) {
            String aggregateId = outboxEvent.getAggregateId();
            if (failedAggregateIds.contains(aggregateId)) {
                continue;
            }
            try {
                dispatchOutboxEvent(outboxEvent).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
                outboxEvent.setStatus(STATUS_SENT);
                outboxEvent.setSentAt(Instant.now());
                outboxEventRepository.save(outboxEvent);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Outbox polling interrupted while publishing event id={}", outboxEvent.getId(), ex);
                return;
            } catch (Exception ex) {
                failedAggregateIds.add(aggregateId);
                log.error("Failed to publish outbox event id={} topic={} aggregateId={}; will retry",
                        outboxEvent.getId(), outboxEvent.getTopic(), aggregateId, ex);
            }
        }
    }

    private CompletableFuture<?> dispatchOutboxEvent(OutboxEvent outboxEvent) throws JsonProcessingException {
        String eventType = outboxEvent.getEventType();
        String topic = outboxEvent.getTopic();

        if (EVENT_TYPE_ORDER_CREATED.equals(eventType) || KafkaTopics.ORDER_CREATED.equals(topic)) {
            OrderCreatedEvent event = objectMapper.readValue(outboxEvent.getPayload(), OrderCreatedEvent.class);
            return orderEventProducer.publishOrderCreated(event);
        }
        if (EVENT_TYPE_ORDER_STATUS_UPDATED.equals(eventType) || KafkaTopics.ORDER_STATUS_UPDATED.equals(topic)) {
            OrderStatusUpdatedEvent event = objectMapper.readValue(outboxEvent.getPayload(), OrderStatusUpdatedEvent.class);
            return orderEventProducer.publishOrderStatusUpdated(event);
        }
        throw new IllegalArgumentException(
                "Unsupported outbox event type '" + eventType + "' for topic '" + topic + "'");
    }
}
