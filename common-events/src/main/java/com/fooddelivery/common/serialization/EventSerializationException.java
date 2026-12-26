package com.fooddelivery.common.serialization;

/**
 * Thrown when serializing or deserializing a platform domain event fails.
 */
public class EventSerializationException extends IllegalStateException {

    public EventSerializationException(String message) {
        super(message);
    }

    public EventSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
