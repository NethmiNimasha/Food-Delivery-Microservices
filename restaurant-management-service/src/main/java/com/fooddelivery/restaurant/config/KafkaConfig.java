package com.fooddelivery.restaurant.config;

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
 * Kafka topic declarations and consumer retry/dead-letter error handling for Restaurant Management Service.
 */
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic restaurantAcceptedTopic() {
        return TopicBuilder.name(KafkaTopics.RESTAURANT_ACCEPTED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic restaurantAcceptedDltTopic() {
        return TopicBuilder.name(KafkaTopics.RESTAURANT_ACCEPTED + KafkaTopics.DLT_SUFFIX)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic foodReadyTopic() {
        return TopicBuilder.name(KafkaTopics.FOOD_READY)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic foodReadyDltTopic() {
        return TopicBuilder.name(KafkaTopics.FOOD_READY + KafkaTopics.DLT_SUFFIX)
                .partitions(3)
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
