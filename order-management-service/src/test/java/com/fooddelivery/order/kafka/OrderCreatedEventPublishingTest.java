package com.fooddelivery.order.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.order.config.KafkaConfig;
import com.fooddelivery.order.dto.CreateOrderRequest;
import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.dto.OrderResponse;
import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderStatusHistory;
import com.fooddelivery.order.entity.OutboxEvent;
import com.fooddelivery.order.repository.OrderRepository;
import com.fooddelivery.order.repository.OrderStatusHistoryRepository;
import com.fooddelivery.order.repository.OutboxEventRepository;
import com.fooddelivery.order.service.OrderService;
import com.fooddelivery.order.service.OrderTotalCalculator;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@DirtiesContext
@EmbeddedKafka(partitions = 1, topics = KafkaTopics.ORDER_CREATED)
class OrderCreatedEventPublishingTest {

    @Autowired
    private EmbeddedKafkaBroker embeddedKafkaBroker;

    @Test
    void createOrderThenOutboxPublishDeliversTypedOrderCreatedEventToKafka() {
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        KafkaProperties kafkaProperties = new KafkaProperties();
        kafkaProperties.setBootstrapServers(List.of(embeddedKafkaBroker.getBrokersAsString()));
        kafkaProperties.getProducer().setAcks("all");
        kafkaProperties.getProducer().setRetries(3);

        KafkaConfig kafkaConfig = new KafkaConfig();
        ProducerFactory<String, Object> producerFactory = kafkaConfig.producerFactory(kafkaProperties, objectMapper);
        KafkaTemplate<String, Object> kafkaTemplate = kafkaConfig.kafkaTemplate(producerFactory);

        OrderRepository orderRepository = mock(OrderRepository.class);
        OrderStatusHistoryRepository historyRepository = mock(OrderStatusHistoryRepository.class);
        OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);

        List<OutboxEvent> outboxStore = new ArrayList<>();
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order order = inv.getArgument(0);
            order.setCreatedAt(java.time.Instant.parse("2026-12-26T06:30:00Z"));
            order.setUpdatedAt(order.getCreatedAt());
            return order;
        });
        when(historyRepository.save(any(OrderStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> {
            OutboxEvent event = inv.getArgument(0);
            outboxStore.removeIf(existing -> existing.getId().equals(event.getId()));
            outboxStore.add(event);
            return event;
        });
        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenAnswer(inv -> outboxStore.stream()
                        .filter(event -> "PENDING".equals(event.getStatus()))
                        .toList());

        OrderService orderService = new OrderService(
                orderRepository, historyRepository, outboxEventRepository, objectMapper, new OrderTotalCalculator());
        OrderEventProducer producer = new OrderEventProducer(kafkaTemplate, "order-management-service");
        OutboxEventPublisher outboxPublisher = new OutboxEventPublisher(
                outboxEventRepository, producer, objectMapper, 5000L);

        OrderResponse created = orderService.createOrder(new CreateOrderRequest(
                "cust-500",
                "rest-900",
                6.9271,
                79.8612,
                "42 Galle Face Terrace, Colombo",
                List.of(new OrderItemRequest("menu-1", "Kottu", 2, new BigDecimal("12.50")))));

        outboxPublisher.publishPendingEvents();

        assertThat(outboxStore).hasSize(1);
        OutboxEvent sentOutbox = outboxStore.get(0);
        assertThat(sentOutbox.getStatus()).isEqualTo("SENT");
        assertThat(sentOutbox.getSentAt()).isNotNull();

        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(
                "order-created-test-group", "true", embeddedKafkaBroker);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        JsonDeserializer<Object> valueDeserializer = new JsonDeserializer<>(objectMapper);
        valueDeserializer.addTrustedPackages("com.fooddelivery.*");
        valueDeserializer.setUseTypeHeaders(true);

        try (Consumer<String, Object> consumer = new DefaultKafkaConsumerFactory<>(
                consumerProps, new StringDeserializer(), valueDeserializer).createConsumer()) {
            embeddedKafkaBroker.consumeFromAnEmbeddedTopic(consumer, KafkaTopics.ORDER_CREATED);
            ConsumerRecord<String, Object> record = KafkaTestUtils.getSingleRecord(
                    consumer, KafkaTopics.ORDER_CREATED, Duration.ofSeconds(10));

            assertThat(record.key()).isEqualTo(created.id());
            assertThat(record.value()).isInstanceOf(OrderCreatedEvent.class);

            OrderCreatedEvent received = (OrderCreatedEvent) record.value();
            assertThat(received.eventId()).isEqualTo(sentOutbox.getId());
            assertThat(received.eventType()).isEqualTo("OrderCreated");
            assertThat(received.orderId()).isEqualTo(created.id());
            assertThat(received.customerId()).isEqualTo("cust-500");
            assertThat(received.restaurantId()).isEqualTo("rest-900");
            assertThat(received.totalAmount()).isEqualByComparingTo("25.00");
            assertThat(received.items()).hasSize(1);
            assertThat(received.deliveryLocation().latitude()).isEqualTo(6.9271);
            assertThat(received.deliveryLocation().longitude()).isEqualTo(79.8612);

            assertThat(new String(record.headers().lastHeader(HeaderNames.EVENT_ID).value(), StandardCharsets.UTF_8))
                    .isEqualTo(sentOutbox.getId());
            assertThat(new String(record.headers().lastHeader(HeaderNames.EVENT_TYPE).value(), StandardCharsets.UTF_8))
                    .isEqualTo("OrderCreated");
            assertThat(new String(record.headers().lastHeader(HeaderNames.SOURCE_SERVICE).value(), StandardCharsets.UTF_8))
                    .isEqualTo("order-management-service");
        } finally {
            producerFactory.reset();
        }
    }
}
