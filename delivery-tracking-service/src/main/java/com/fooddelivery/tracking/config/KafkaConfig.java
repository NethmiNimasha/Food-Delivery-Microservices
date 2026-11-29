package com.fooddelivery.tracking.config;

import com.fooddelivery.common.constant.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

/**
 * Kafka topic declarations and consumer retry/dead-letter error handling for Delivery Tracking Service.
 */
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic deliveryLocationUpdatedTopic() {
        return TopicBuilder.name(KafkaTopics.DELIVERY_LOCATION_UPDATED)
                .partitions(6)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic deliveryLocationUpdatedDltTopic() {
        return TopicBuilder.name(KafkaTopics.DELIVERY_LOCATION_UPDATED + KafkaTopics.DLT_SUFFIX)
                .partitions(6)
                .replicas(1)
                .build();
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<?, ?> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + KafkaTopics.DLT_SUFFIX, record.partition()));

        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(4000L);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class, IllegalStateException.class);
        return errorHandler;
    }
}
