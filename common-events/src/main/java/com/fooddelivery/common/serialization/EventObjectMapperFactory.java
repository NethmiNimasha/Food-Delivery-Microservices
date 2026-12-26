package com.fooddelivery.common.serialization;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Factory creating and configuring Jackson {@link ObjectMapper} instances for canonical event JSON serialization.
 */
public final class EventObjectMapperFactory {

    private EventObjectMapperFactory() {
    }

    /**
     * Creates a new {@link ObjectMapper} configured with ISO-8601 timestamps and forward-compatible deserialization.
     */
    public static ObjectMapper create() {
        return configure(new ObjectMapper());
    }

    /**
     * Returns a configured defensive copy of {@code source}, or a new instance when {@code source} is null.
     */
    public static ObjectMapper configureCopy(ObjectMapper source) {
        if (source == null) {
            return create();
        }
        return configure(source.copy());
    }

    /**
     * Applies canonical event serialization settings to {@code mapper} and returns it.
     */
    public static ObjectMapper configure(ObjectMapper mapper) {
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return mapper;
    }
}
