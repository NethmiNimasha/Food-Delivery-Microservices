package com.fooddelivery.matching.repository;

import com.fooddelivery.matching.entity.ProcessedEvent;
import com.fooddelivery.matching.entity.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
