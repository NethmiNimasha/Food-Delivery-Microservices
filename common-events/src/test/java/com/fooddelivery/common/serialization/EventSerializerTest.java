package com.fooddelivery.common.serialization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.DeliveryAssignedEvent;
import com.fooddelivery.common.event.DeliveryLocationUpdatedEvent;
import com.fooddelivery.common.event.FoodReadyEvent;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.common.event.RestaurantAcceptedEvent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventSerializerTest {

    private final EventSerializer serializer = new EventSerializer();

    @Test
    void serializesAndDeserializesAllCanonicalPlatformEventsWithIsoTimestamps() {
        Instant timestamp = Instant.parse("2026-12-26T10:30:00Z");

        OrderCreatedEvent orderCreated = new OrderCreatedEvent(
                "evt-1",
                EventTypeRegistry.EVENT_ORDER_CREATED,
                "order-1",
                "cust-1",
                "rest-1",
                new BigDecimal("2500.00"),
                List.of(new OrderCreatedEvent.OrderItemPayload("m-1", "Kottu", 2, new BigDecimal("1250.00"))),
                new OrderCreatedEvent.GeoPoint(6.9271, 79.8612),
                timestamp);

        String orderCreatedJson = serializer.serialize(orderCreated);
        assertThat(orderCreatedJson).contains("\"2026-12-26T10:30:00Z\"");
        assertThat(serializer.deserialize(orderCreatedJson, EventTypeRegistry.EVENT_ORDER_CREATED, null))
                .isEqualTo(orderCreated);
        assertThat(serializer.deserialize(orderCreatedJson, null, KafkaTopics.ORDER_CREATED))
                .isEqualTo(orderCreated);

        byte[] orderCreatedBytes = serializer.serializeToBytes(orderCreated);
        assertThat(serializer.deserialize(orderCreatedBytes, OrderCreatedEvent.class)).isEqualTo(orderCreated);

        OrderStatusUpdatedEvent statusUpdated = new OrderStatusUpdatedEvent(
                "evt-2",
                EventTypeRegistry.EVENT_ORDER_STATUS_UPDATED,
                "order-1",
                OrderStatus.ORDER_PLACED,
                OrderStatus.RESTAURANT_ACCEPTED,
                "rest-1",
                "Accepted",
                timestamp);
        assertRoundTrip(statusUpdated, EventTypeRegistry.EVENT_ORDER_STATUS_UPDATED, KafkaTopics.ORDER_STATUS_UPDATED);

        RestaurantAcceptedEvent restaurantAccepted = new RestaurantAcceptedEvent(
                "evt-3",
                EventTypeRegistry.EVENT_RESTAURANT_ACCEPTED,
                "order-1",
                "rest-1",
                20,
                timestamp);
        assertRoundTrip(restaurantAccepted, EventTypeRegistry.EVENT_RESTAURANT_ACCEPTED, KafkaTopics.RESTAURANT_ACCEPTED);

        FoodReadyEvent foodReady = new FoodReadyEvent(
                "evt-4",
                EventTypeRegistry.EVENT_FOOD_READY,
                "order-1",
                "rest-1",
                6.9271,
                79.8612,
                timestamp);
        assertRoundTrip(foodReady, EventTypeRegistry.EVENT_FOOD_READY, KafkaTopics.FOOD_READY);

        DeliveryAssignedEvent deliveryAssigned = new DeliveryAssignedEvent(
                "evt-5",
                EventTypeRegistry.EVENT_DELIVERY_ASSIGNED,
                "order-1",
                "assign-1",
                "partner-1",
                "ASSIGNED",
                timestamp);
        assertRoundTrip(deliveryAssigned, EventTypeRegistry.EVENT_DELIVERY_ASSIGNED, KafkaTopics.DELIVERY_ASSIGNED);

        DeliveryLocationUpdatedEvent locationUpdated = new DeliveryLocationUpdatedEvent(
                "evt-6",
                EventTypeRegistry.EVENT_DELIVERY_LOCATION_UPDATED,
                "partner-1",
                "order-1",
                6.9300,
                79.8600,
                timestamp);
        assertRoundTrip(locationUpdated, EventTypeRegistry.EVENT_DELIVERY_LOCATION_UPDATED, KafkaTopics.DELIVERY_LOCATION_UPDATED);
    }

    @Test
    void ignoresUnknownFieldsForForwardCompatibility() {
        String payloadWithExtraField = """
                {
                  "eventId": "evt-9",
                  "eventType": "RestaurantAccepted",
                  "orderId": "order-9",
                  "restaurantId": "rest-9",
                  "estimatedPrepMinutes": 15,
                  "timestamp": "2026-12-26T12:00:00Z",
                  "futureMetadata": "ignored"
                }
                """;

        RestaurantAcceptedEvent event = serializer.deserialize(payloadWithExtraField, RestaurantAcceptedEvent.class);
        assertThat(event.orderId()).isEqualTo("order-9");
        assertThat(event.estimatedPrepMinutes()).isEqualTo(15);
    }

    @Test
    void configureCopyDoesNotMutateCallerMapperAndRejectsInvalidInputs() {
        ObjectMapper rawMapper = new ObjectMapper();
        ObjectMapper configured = EventObjectMapperFactory.configureCopy(rawMapper);
        assertThat(configured).isNotSameAs(rawMapper);
        assertThat(EventObjectMapperFactory.configureCopy(null)).isNotNull();

        assertThatThrownBy(() -> serializer.serialize(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> serializer.deserialize("  ", OrderCreatedEvent.class))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> serializer.deserialize("{}", (Class<OrderCreatedEvent>) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> serializer.deserialize(new byte[0], OrderCreatedEvent.class))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> serializer.deserialize("{}".getBytes(StandardCharsets.UTF_8), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> serializer.deserialize("{bad", OrderCreatedEvent.class))
                .isInstanceOf(EventSerializationException.class);
        assertThatThrownBy(() -> serializer.deserialize("{bad".getBytes(StandardCharsets.UTF_8), OrderCreatedEvent.class))
                .isInstanceOf(EventSerializationException.class);
        assertThatThrownBy(() -> serializer.deserialize("{}", "UnknownType", "unknown-topic"))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("Unsupported event type");

        ObjectMapper failingMapper = new ObjectMapper() {
            @Override
            public String writeValueAsString(Object value) throws JsonProcessingException {
                throw new JsonProcessingException("boom") {};
            }
        };
        EventSerializer failingSerializer = new EventSerializer(failingMapper);
        OrderCreatedEvent event = new OrderCreatedEvent(
                "e", "OrderCreated", "o", "c", "r", BigDecimal.ONE, List.of(),
                new OrderCreatedEvent.GeoPoint(6.9, 79.8), Instant.now());
        assertThatThrownBy(() -> failingSerializer.serialize(event))
                .isInstanceOf(EventSerializationException.class)
                .hasMessageContaining("OrderCreatedEvent");
    }

    @Test
    void registryHandlesBlankAndUnknownLookupsSafely() {
        assertThat(EventTypeRegistry.findByEventType(null)).isEmpty();
        assertThat(EventTypeRegistry.findByEventType("   ")).isEmpty();
        assertThat(EventTypeRegistry.findByTopic(null)).isEmpty();
        assertThat(EventTypeRegistry.findByTopic("  ")).isEmpty();
        assertThat(EventTypeRegistry.resolve("Unknown", "unknown-topic")).isEmpty();
        assertThat(EventTypeRegistry.resolve(" OrderCreated ", null))
                .contains(OrderCreatedEvent.class);
    }

    private void assertRoundTrip(Object event, String eventType, String topic) {
        String json = serializer.serialize(event);
        assertThat(serializer.deserialize(json, eventType, null)).isEqualTo(event);
        assertThat(serializer.deserialize(json, null, topic)).isEqualTo(event);
    }
}
