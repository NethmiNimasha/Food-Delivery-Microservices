package com.fooddelivery.matching;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Delivery Matching microservice.
 */
@SpringBootApplication
@EnableFeignClients
@EnableScheduling
public class DeliveryMatchingApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeliveryMatchingApplication.class, args);
    }
}
