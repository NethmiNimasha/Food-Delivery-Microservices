package com.fooddelivery.restaurant.health;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Checks Apache Kafka broker cluster connectivity for Actuator health and readiness probes.
 */
@Component("kafka")
public class KafkaHealthIndicator implements HealthIndicator {

    private static final int TIMEOUT_MS = 3000;

    private final KafkaAdmin kafkaAdmin;
    private final Function<Map<String, Object>, AdminClient> adminClientFactory;

    @Autowired
    public KafkaHealthIndicator(KafkaAdmin kafkaAdmin) {
        this(kafkaAdmin, AdminClient::create);
    }

    KafkaHealthIndicator(KafkaAdmin kafkaAdmin, Function<Map<String, Object>, AdminClient> adminClientFactory) {
        this.kafkaAdmin = kafkaAdmin;
        this.adminClientFactory = adminClientFactory;
    }

    @Override
    public Health health() {
        DescribeClusterOptions options = new DescribeClusterOptions().timeoutMs(TIMEOUT_MS);
        try (AdminClient client = adminClientFactory.apply(kafkaAdmin.getConfigurationProperties())) {
            DescribeClusterResult cluster = client.describeCluster(options);
            String clusterId = cluster.clusterId().get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
            int nodeCount = cluster.nodes().get(TIMEOUT_MS, TimeUnit.MILLISECONDS).size();
            return Health.up()
                    .withDetail("clusterId", clusterId)
                    .withDetail("nodeCount", nodeCount)
                    .build();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Health.down(ex).build();
        } catch (Exception ex) {
            return Health.down(ex).build();
        }
    }
}
