package com.fooddelivery.common.constant;

/**
 * Standard HTTP and Kafka header names for distributed tracing and event metadata.
 */
public final class HeaderNames {

    public static final String CORRELATION_ID = "X-Correlation-Id";
    public static final String EVENT_ID = "X-Event-Id";
    public static final String EVENT_TYPE = "X-Event-Type";
    public static final String SOURCE_SERVICE = "X-Source-Service";

    private HeaderNames() {
    }
}
