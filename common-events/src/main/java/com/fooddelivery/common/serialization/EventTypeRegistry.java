package com.fooddelivery.common.serialization;

import com.fooddelivery.common.constant.KafkaTopics;
import com.fooddelivery.common.event.DeliveryAssignedEvent;
import com.fooddelivery.common.event.DeliveryLocationUpdatedEvent;
import com.fooddelivery.common.event.FoodReadyEvent;
import com.fooddelivery.common.event.OrderCreatedEvent;
import com.fooddelivery.common.event.OrderStatusUpdatedEvent;
import com.fooddelivery.common.event.RestaurantAcceptedEvent;

import java.util.Map;
import java.util.Optional;

/**
 * Canonical registry mapping event type names and Kafka topics to shared event contract classes.
 */
public final class EventTypeRegistry {

    public static final String EVENT_ORDER_CREATED = "OrderCreated";
    public static final String EVENT_ORDER_STATUS_UPDATED = "OrderStatusUpdated";
    public static final String EVENT_RESTAURANT_ACCEPTED = "RestaurantAccepted";
    public static final String EVENT_FOOD_READY = "FoodReady";
    public static final String EVENT_DELIVERY_ASSIGNED = "DeliveryAssigned";
    public static final String EVENT_DELIVERY_LOCATION_UPDATED = "DeliveryLocationUpdated";

    private static final Map<String, Class<?>> EVENT_TYPE_CLASSES = Map.of(
            EVENT_ORDER_CREATED, OrderCreatedEvent.class,
            EVENT_ORDER_STATUS_UPDATED, OrderStatusUpdatedEvent.class,
            EVENT_RESTAURANT_ACCEPTED, RestaurantAcceptedEvent.class,
            EVENT_FOOD_READY, FoodReadyEvent.class,
            EVENT_DELIVERY_ASSIGNED, DeliveryAssignedEvent.class,
            EVENT_DELIVERY_LOCATION_UPDATED, DeliveryLocationUpdatedEvent.class
    );

    private static final Map<String, Class<?>> TOPIC_CLASSES = Map.of(
            KafkaTopics.ORDER_CREATED, OrderCreatedEvent.class,
            KafkaTopics.ORDER_STATUS_UPDATED, OrderStatusUpdatedEvent.class,
            KafkaTopics.RESTAURANT_ACCEPTED, RestaurantAcceptedEvent.class,
            KafkaTopics.FOOD_READY, FoodReadyEvent.class,
            KafkaTopics.DELIVERY_ASSIGNED, DeliveryAssignedEvent.class,
            KafkaTopics.DELIVERY_LOCATION_UPDATED, DeliveryLocationUpdatedEvent.class
    );

    private EventTypeRegistry() {
    }

    /**
     * Resolves the Java event class for a canonical event type name.
     */
    public static Optional<Class<?>> findByEventType(String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(EVENT_TYPE_CLASSES.get(eventType.trim()));
    }

    /**
     * Resolves the Java event class for a canonical Kafka topic name.
     */
    public static Optional<Class<?>> findByTopic(String topic) {
        if (topic == null || topic.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(TOPIC_CLASSES.get(topic.trim()));
    }

    /**
     * Resolves the Java event class using {@code eventType} first, falling back to {@code topic}.
     */
    public static Optional<Class<?>> resolve(String eventType, String topic) {
        return findByEventType(eventType).or(() -> findByTopic(topic));
    }
}
