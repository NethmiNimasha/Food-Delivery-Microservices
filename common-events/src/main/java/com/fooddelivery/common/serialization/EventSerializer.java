package com.fooddelivery.common.serialization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Serializes and deserializes canonical platform event payloads to and from JSON.
 */
public class EventSerializer {

    private final ObjectMapper objectMapper;

    public EventSerializer() {
        this(EventObjectMapperFactory.create());
    }

    public EventSerializer(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "ObjectMapper must not be null");
    }

    /**
     * Serializes an event instance into a JSON string.
     */
    public String serialize(Object event) {
        if (event == null) {
            throw new IllegalArgumentException("Event must not be null");
        }
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new EventSerializationException(
                    "Failed to serialize " + event.getClass().getSimpleName() + " payload",
                    ex);
        }
    }

    /**
     * Serializes an event instance into UTF-8 encoded JSON bytes.
     */
    public byte[] serializeToBytes(Object event) {
        return serialize(event).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Deserializes a JSON string into the specified target event class.
     */
    public <T> T deserialize(String json, Class<T> targetType) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Event JSON payload must not be blank");
        }
        if (targetType == null) {
            throw new IllegalArgumentException("Target event class must not be null");
        }
        try {
            return objectMapper.readValue(json, targetType);
        } catch (JsonProcessingException ex) {
            throw new EventSerializationException(
                    "Failed to deserialize " + targetType.getSimpleName() + " payload",
                    ex);
        }
    }

    /**
     * Deserializes UTF-8 JSON bytes into the specified target event class.
     */
    public <T> T deserialize(byte[] bytes, Class<T> targetType) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Event JSON byte payload must not be empty");
        }
        if (targetType == null) {
            throw new IllegalArgumentException("Target event class must not be null");
        }
        try {
            return objectMapper.readValue(bytes, targetType);
        } catch (IOException ex) {
            throw new EventSerializationException(
                    "Failed to deserialize " + targetType.getSimpleName() + " payload",
                    ex);
        }
    }

    /**
     * Resolves the event type using {@code eventType} or {@code topic} and deserializes the JSON payload.
     */
    public Object deserialize(String json, String eventType, String topic) {
        Class<?> targetType = EventTypeRegistry.resolve(eventType, topic)
                .orElseThrow(() -> new EventSerializationException(
                        "Unsupported event type '" + eventType + "' for topic '" + topic + "'"));
        return deserialize(json, targetType);
    }
}
