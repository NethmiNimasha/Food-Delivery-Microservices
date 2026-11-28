package com.fooddelivery.common.constant;

/**
 * Canonical Apache Kafka topic names shared across all food delivery microservices.
 */
public final class KafkaTopics {

    public static final String ORDER_CREATED = "order-created";
    public static final String RESTAURANT_ACCEPTED = "restaurant-accepted";
    public static final String FOOD_READY = "food-ready";
    public static final String DELIVERY_ASSIGNED = "delivery-assigned";
    public static final String DELIVERY_LOCATION_UPDATED = "delivery-location-updated";
    public static final String ORDER_STATUS_UPDATED = "order-status-updated";

    public static final String DLT_SUFFIX = ".DLT";

    private KafkaTopics() {
    }
}
