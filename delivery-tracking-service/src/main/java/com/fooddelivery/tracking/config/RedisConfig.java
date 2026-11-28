package com.fooddelivery.tracking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis Geospatial operations configuration for Delivery Tracking Service.
 */
@Configuration
public class RedisConfig {

    @Bean
    public GeoOperations<String, String> geoOperations(StringRedisTemplate stringRedisTemplate) {
        return stringRedisTemplate.opsForGeo();
    }
}
