package com.fooddelivery.restaurant.repository;

import com.fooddelivery.restaurant.entity.ProcessedEvent;
import com.fooddelivery.restaurant.entity.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
