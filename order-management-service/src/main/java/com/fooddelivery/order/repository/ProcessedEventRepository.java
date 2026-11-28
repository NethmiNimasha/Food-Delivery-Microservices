package com.fooddelivery.order.repository;

import com.fooddelivery.order.entity.ProcessedEvent;
import com.fooddelivery.order.entity.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
