package com.fooddelivery.order.repository;

import com.fooddelivery.order.entity.OrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link OrderStatusHistory} audit trail persistence and queries.
 */
public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {

    List<OrderStatusHistory> findByOrderIdOrderByChangedAtAscIdAsc(String orderId);

    long countByOrderId(String orderId);
}
