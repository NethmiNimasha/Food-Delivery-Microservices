package com.fooddelivery.order.kafka;

import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.order.config.CorrelationIdFilter;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Headers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

/**
 * Publishes order domain events to Apache Kafka with partitioning keys and tracing headers.
 */
@Component
public class OrderEventProducer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String sourceService;

    public OrderEventProducer(
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${spring.application.name:order-management-service}") String sourceService) {
        this.kafkaTemplate = kafkaTemplate;
        this.sourceService = sourceService;
    }

    /**
     * Publishes an {@link OrderCreatedEvent} to the {@code order-created} topic keyed by order ID.
     */
    public CompletableFuture<SendResult<String, Object>> publishOrderCreated(OrderCreatedEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("OrderCreatedEvent must not be null");
        }
        return publishEvent(
                KafkaTopics.ORDER_CREATED,
                event.orderId(),
                event,
                event.eventId(),
                event.eventType());
    }

    /**
     * Publishes an {@link OrderStatusUpdatedEvent} to the {@code order-status-updated} topic keyed by order ID.
     */
    public CompletableFuture<SendResult<String, Object>> publishOrderStatusUpdated(OrderStatusUpdatedEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("OrderStatusUpdatedEvent must not be null");
        }
        return publishEvent(
                KafkaTopics.ORDER_STATUS_UPDATED,
                event.orderId(),
                event,
                event.eventId(),
                event.eventType());
    }

    /**
     * Sends an event payload to the specified Kafka topic with standard metadata and correlation headers.
     */
    public CompletableFuture<SendResult<String, Object>> publishEvent(
            String topic,
            String key,
            Object payload,
            String eventId,
            String eventType) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("Kafka topic must not be blank");
        }
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Kafka record key must not be blank");
        }
        if (payload == null) {
            throw new IllegalArgumentException("Kafka event payload must not be null");
        }

        ProducerRecord<String, Object> record = new ProducerRecord<>(topic.trim(), key.trim(), payload);
        Headers headers = record.headers();
        addHeaderIfPresent(headers, HeaderNames.EVENT_ID, eventId);
        addHeaderIfPresent(headers, HeaderNames.EVENT_TYPE, eventType);
        addHeaderIfPresent(headers, HeaderNames.SOURCE_SERVICE, sourceService);
        addHeaderIfPresent(headers, HeaderNames.CORRELATION_ID, MDC.get(CorrelationIdFilter.MDC_KEY));

        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(record);
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish Kafka event id={} type={} to topic={} key={}",
                        eventId, eventType, topic, key, ex);
            } else if (result != null && result.getRecordMetadata() != null) {
                log.debug("Published Kafka event id={} type={} to topic={} partition={} offset={}",
                        eventId,
                        eventType,
                        result.getRecordMetadata().topic(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
        return future;
    }

    private void addHeaderIfPresent(Headers headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.add(name, value.trim().getBytes(StandardCharsets.UTF_8));
        }
    }
}
