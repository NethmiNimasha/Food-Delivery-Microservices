package com.fooddelivery.restaurant.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes service health, liveness, and readiness endpoints backed by Spring Boot Actuator.
 */
@RestController
@RequestMapping("/api/health")
@Tag(name = "Health", description = "Service health, liveness, and readiness endpoints")
public class HealthController {

    private final HealthEndpoint healthEndpoint;

    public HealthController(HealthEndpoint healthEndpoint) {
        this.healthEndpoint = healthEndpoint;
    }

    @GetMapping
    @Operation(summary = "Get overall service health status")
    public ResponseEntity<HealthComponent> health() {
        return toResponse(healthEndpoint.health());
    }

    @GetMapping("/liveness")
    @Operation(summary = "Get service liveness probe status")
    public ResponseEntity<HealthComponent> liveness() {
        return toResponse(healthEndpoint.healthForPath("liveness"));
    }

    @GetMapping("/readiness")
    @Operation(summary = "Get service readiness probe status")
    public ResponseEntity<HealthComponent> readiness() {
        return toResponse(healthEndpoint.healthForPath("readiness"));
    }

    private ResponseEntity<HealthComponent> toResponse(HealthComponent component) {
        if (component == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        HttpStatus status = Status.UP.equals(component.getStatus())
                ? HttpStatus.OK
                : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(component);
    }
}
