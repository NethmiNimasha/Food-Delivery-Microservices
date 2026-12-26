package com.fooddelivery.order.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.serialization.EventSerializer;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonSerializer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class KafkaConfigTest {

    private final KafkaConfig kafkaConfig = new KafkaConfig();

    @Test
    void buildsIdempotentProducerFactoryAndKafkaTemplate() {
        KafkaProperties kafkaProperties = new KafkaProperties();
        kafkaProperties.setBootstrapServers(java.util.List.of("localhost:9092"));
        kafkaProperties.getProducer().setAcks("all");
        kafkaProperties.getProducer().setRetries(5);

        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        ProducerFactory<String, Object> producerFactory = kafkaConfig.producerFactory(kafkaProperties, objectMapper);
        KafkaTemplate<String, Object> kafkaTemplate = kafkaConfig.kafkaTemplate(producerFactory);

        assertThat(producerFactory.getConfigurationProperties())
                .containsEntry(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, java.util.List.of("localhost:9092"))
                .containsEntry(ProducerConfig.ACKS_CONFIG, "all")
                .containsEntry(ProducerConfig.RETRIES_CONFIG, 5)
                .containsEntry(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true)
                .containsEntry(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 5)
                .containsEntry(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class)
                .containsEntry(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        assertThat(kafkaTemplate.getProducerFactory()).isSameAs(producerFactory);

        EventSerializer serializer = kafkaConfig.eventSerializer(new ObjectMapper());
        String json = serializer.serialize(new OrderCreatedEvent(
                "evt-1",
                "OrderCreated",
                "order-1",
                "cust-1",
                "rest-1",
                java.math.BigDecimal.TEN,
                java.util.List.of(),
                new OrderCreatedEvent.GeoPoint(6.9, 79.8),
                java.time.Instant.parse("2026-12-26T10:30:00Z")));
        assertThat(json).contains("\"2026-12-26T10:30:00Z\"");
    }

    @Test
    void declaresOrderTopicsAndDeadLetterTopicsWithExpectedPartitions() {
        NewTopic orderCreated = kafkaConfig.orderCreatedTopic();
        NewTopic orderCreatedDlt = kafkaConfig.orderCreatedDltTopic();
        NewTopic orderStatusUpdated = kafkaConfig.orderStatusUpdatedTopic();
        NewTopic orderStatusUpdatedDlt = kafkaConfig.orderStatusUpdatedDltTopic();

        assertThat(orderCreated.name()).isEqualTo(KafkaTopics.ORDER_CREATED);
        assertThat(orderCreated.numPartitions()).isEqualTo(3);
        assertThat(orderCreated.replicationFactor()).isEqualTo((short) 1);

        assertThat(orderCreatedDlt.name()).isEqualTo(KafkaTopics.ORDER_CREATED + KafkaTopics.DLT_SUFFIX);
        assertThat(orderCreatedDlt.numPartitions()).isEqualTo(3);

        assertThat(orderStatusUpdated.name()).isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED);
        assertThat(orderStatusUpdated.numPartitions()).isEqualTo(3);

        assertThat(orderStatusUpdatedDlt.name())
                .isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED + KafkaTopics.DLT_SUFFIX);
        assertThat(orderStatusUpdatedDlt.numPartitions()).isEqualTo(3);
    }

    @Test
    void buildsDefaultErrorHandlerWithKafkaTemplate() {
        KafkaTemplate<?, ?> kafkaTemplate = mock(KafkaTemplate.class);
        DefaultErrorHandler errorHandler = kafkaConfig.kafkaErrorHandler(kafkaTemplate);

        assertThat(errorHandler).isNotNull();
    }
}
