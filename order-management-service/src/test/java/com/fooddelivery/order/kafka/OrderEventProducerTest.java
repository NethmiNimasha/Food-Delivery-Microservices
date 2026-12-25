package com.fooddelivery.order.kafka;

import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.order.config.CorrelationIdFilter;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderEventProducerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private OrderEventProducer producer;

    @BeforeEach
    void setUp() {
        producer = new OrderEventProducer(kafkaTemplate, "order-management-service");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishOrderCreatedSendsRecordWithPartitionKeyAndTracingHeaders() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-kafka-101");
        OrderCreatedEvent event = new OrderCreatedEvent(
                "evt-101",
                "OrderCreated",
                "order-101",
                "cust-101",
                "rest-202",
                new BigDecimal("25.00"),
                List.of(new OrderCreatedEvent.OrderItemPayload("m-1", "Burger", 2, new BigDecimal("12.50"))),
                new OrderCreatedEvent.GeoPoint(6.9271, 79.8612),
                Instant.parse("2026-12-25T10:00:00Z"));

        RecordMetadata metadata = new RecordMetadata(
                new TopicPartition(KafkaTopics.ORDER_CREATED, 1), 0L, 42, 0L, 0, 0);
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(new SendResult<>(null, metadata)));

        CompletableFuture<SendResult<String, Object>> result = producer.publishOrderCreated(event);

        assertThat(result).isCompleted();
        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, Object> record = captor.getValue();
        assertThat(record.topic()).isEqualTo(KafkaTopics.ORDER_CREATED);
        assertThat(record.key()).isEqualTo("order-101");
        assertThat(record.value()).isEqualTo(event);
        assertThat(headerValue(record, HeaderNames.EVENT_ID)).isEqualTo("evt-101");
        assertThat(headerValue(record, HeaderNames.EVENT_TYPE)).isEqualTo("OrderCreated");
        assertThat(headerValue(record, HeaderNames.SOURCE_SERVICE)).isEqualTo("order-management-service");
        assertThat(headerValue(record, HeaderNames.CORRELATION_ID)).isEqualTo("corr-kafka-101");
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishOrderStatusUpdatedOmitsBlankCorrelationHeaderWhenAbsent() {
        OrderStatusUpdatedEvent event = new OrderStatusUpdatedEvent(
                "evt-202",
                "OrderStatusUpdated",
                "order-202",
                OrderStatus.ORDER_PLACED,
                OrderStatus.CANCELLED,
                "cust-202",
                "Changed mind",
                Instant.parse("2026-12-25T10:05:00Z"));

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        producer.publishOrderStatusUpdated(event);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, Object> record = captor.getValue();
        assertThat(record.topic()).isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED);
        assertThat(record.key()).isEqualTo("order-202");
        assertThat(record.value()).isEqualTo(event);
        assertThat(headerValue(record, HeaderNames.EVENT_ID)).isEqualTo("evt-202");
        assertThat(headerValue(record, HeaderNames.EVENT_TYPE)).isEqualTo("OrderStatusUpdated");
        assertThat(headerValue(record, HeaderNames.SOURCE_SERVICE)).isEqualTo("order-management-service");
        assertThat(record.headers().lastHeader(HeaderNames.CORRELATION_ID)).isNull();
    }

    @Test
    void rejectsNullOrBlankArgumentsBeforeSending() {
        assertThatThrownBy(() -> producer.publishOrderCreated(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> producer.publishOrderStatusUpdated(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> producer.publishEvent(" ", "order-1", new Object(), "e-1", "Type"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> producer.publishEvent(KafkaTopics.ORDER_CREATED, " ", new Object(), "e-1", "Type"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> producer.publishEvent(KafkaTopics.ORDER_CREATED, "order-1", null, "e-1", "Type"))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(kafkaTemplate);
    }

    private String headerValue(ProducerRecord<String, Object> record, String headerName) {
        Header header = record.headers().lastHeader(headerName);
        return header != null ? new String(header.value(), StandardCharsets.UTF_8) : null;
    }
}
