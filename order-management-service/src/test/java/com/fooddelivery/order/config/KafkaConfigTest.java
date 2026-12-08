package com.fooddelivery.order.config;

import com.fooddelivery.common.constant.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class KafkaConfigTest {

    private final KafkaConfig kafkaConfig = new KafkaConfig();

    @Test
    void declaresOrderTopicsAndDeadLetterTopicsWithExpectedPartitions() {
        NewTopic orderCreated = kafkaConfig.orderCreatedTopic();
        NewTopic orderCreatedDlt = kafkaConfig.orderCreatedDltTopic();
        NewTopic orderStatusUpdated = kafkaConfig.orderStatusUpdatedTopic();
        NewTopic orderStatusUpdatedDlt = kafkaConfig.orderStatusUpdatedDltTopic();

        assertThat(orderCreated.name()).isEqualTo(KafkaTopics.ORDER_CREATED);
        assertThat(orderCreated.numPartitions()).isEqualTo(3);
        assertThat(orderCreated.replicationFactor()).isEqualTo((short) 1);

        assertThat(orderCreatedDlt.name()).isEqualTo(KafkaTopics.ORDER_CREATED + KafkaTopics.DLT_SUFFIX);
        assertThat(orderCreatedDlt.numPartitions()).isEqualTo(3);

        assertThat(orderStatusUpdated.name()).isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED);
        assertThat(orderStatusUpdated.numPartitions()).isEqualTo(3);

        assertThat(orderStatusUpdatedDlt.name())
                .isEqualTo(KafkaTopics.ORDER_STATUS_UPDATED + KafkaTopics.DLT_SUFFIX);
        assertThat(orderStatusUpdatedDlt.numPartitions()).isEqualTo(3);
    }

    @Test
    void buildsDefaultErrorHandlerWithKafkaTemplate() {
        KafkaTemplate<?, ?> kafkaTemplate = mock(KafkaTemplate.class);
        DefaultErrorHandler errorHandler = kafkaConfig.kafkaErrorHandler(kafkaTemplate);

        assertThat(errorHandler).isNotNull();
    }
}
