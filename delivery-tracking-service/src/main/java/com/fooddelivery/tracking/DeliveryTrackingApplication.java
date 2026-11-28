package com.fooddelivery.tracking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Delivery Tracking microservice.
 */
@SpringBootApplication
@EnableScheduling
public class DeliveryTrackingApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeliveryTrackingApplication.class, args);
    }
}
