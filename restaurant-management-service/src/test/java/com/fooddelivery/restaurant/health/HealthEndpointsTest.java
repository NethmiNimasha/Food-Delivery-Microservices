package com.fooddelivery.restaurant.health;

import com.fooddelivery.restaurant.controller.HealthController;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaAdmin;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthEndpointsTest {

    @Test
    void kafkaHealthIndicatorReturnsUpWhenClusterIsReachable() {
        KafkaAdmin kafkaAdmin = mock(KafkaAdmin.class);
        when(kafkaAdmin.getConfigurationProperties()).thenReturn(Map.of("bootstrap.servers", "localhost:9092"));

        AdminClient adminClient = mock(AdminClient.class);
        DescribeClusterResult clusterResult = mock(DescribeClusterResult.class);
        when(adminClient.describeCluster(any(DescribeClusterOptions.class))).thenReturn(clusterResult);
        when(clusterResult.clusterId()).thenReturn(KafkaFuture.completedFuture("cluster-1"));
        Collection<Node> nodes = List.of(new Node(1, "localhost", 9092));
        when(clusterResult.nodes()).thenReturn(KafkaFuture.completedFuture(nodes));

        KafkaHealthIndicator indicator = new KafkaHealthIndicator(kafkaAdmin, props -> adminClient);
        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("clusterId", "cluster-1").containsEntry("nodeCount", 1);
    }

    @Test
    void kafkaHealthIndicatorReturnsDownWhenClusterFails() {
        KafkaAdmin kafkaAdmin = mock(KafkaAdmin.class);
        when(kafkaAdmin.getConfigurationProperties()).thenReturn(Map.of("bootstrap.servers", "localhost:9092"));

        KafkaHealthIndicator indicator = new KafkaHealthIndicator(kafkaAdmin, props -> {
            throw new IllegalStateException("Broker unavailable");
        });

        Health health = indicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void healthControllerMapsActuatorStatusesToHttpCodes() {
        HealthEndpoint endpoint = mock(HealthEndpoint.class);
        when(endpoint.health()).thenReturn(Health.up().build());
        when(endpoint.healthForPath("liveness")).thenReturn(Health.up().build());
        when(endpoint.healthForPath("readiness")).thenReturn(Health.down().build());

        HealthController controller = new HealthController(endpoint);

        assertThat(controller.health().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.liveness().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.readiness().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
