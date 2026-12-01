package com.fooddelivery.order.repository;

import com.fooddelivery.order.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link OrderItem} persistence and line-item queries.
 */
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderIdOrderByIdAsc(String orderId);

    List<OrderItem> findByOrderIdAndMenuItemId(String orderId, String menuItemId);

    long countByOrderId(String orderId);

    void deleteByOrderId(String orderId);
}
