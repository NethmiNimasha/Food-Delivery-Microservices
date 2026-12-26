package com.fooddelivery.order.kafka;

import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.common.serialization.EventSerializer;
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

    private final OutboxEventRepository outboxEventRepository;
    private final OrderEventProducer orderEventProducer;
    private final EventSerializer eventSerializer;
    private final long sendTimeoutMs;

    public OutboxEventPublisher(
            OutboxEventRepository outboxEventRepository,
            OrderEventProducer orderEventProducer,
            EventSerializer eventSerializer,
            @Value("${order.outbox.send-timeout-ms:10000}") long sendTimeoutMs) {
        this.outboxEventRepository = outboxEventRepository;
        this.orderEventProducer = orderEventProducer;
        this.eventSerializer = eventSerializer;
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

    private CompletableFuture<?> dispatchOutboxEvent(OutboxEvent outboxEvent) {
        Object payload = eventSerializer.deserialize(
                outboxEvent.getPayload(),
                outboxEvent.getEventType(),
                outboxEvent.getTopic());

        if (payload instanceof OrderCreatedEvent event) {
            return orderEventProducer.publishOrderCreated(event);
        }
        if (payload instanceof OrderStatusUpdatedEvent event) {
            return orderEventProducer.publishOrderStatusUpdated(event);
        }
        return orderEventProducer.publishEvent(
                outboxEvent.getTopic(),
                outboxEvent.getAggregateId(),
                payload,
                outboxEvent.getId(),
                outboxEvent.getEventType());
    }
}
