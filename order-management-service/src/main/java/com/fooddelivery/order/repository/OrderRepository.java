package com.fooddelivery.order.repository;

import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Order} aggregate persistence and queries.
 */
public interface OrderRepository extends JpaRepository<Order, String> {

    @EntityGraph(attributePaths = "items")
    Optional<Order> findWithItemsById(String id);

    @EntityGraph(attributePaths = "items")
    List<Order> findWithItemsByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    Page<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId, Pageable pageable);

    List<Order> findByCustomerIdAndStatusOrderByCreatedAtDesc(String customerId, OrderStatus status);

    List<Order> findByRestaurantIdOrderByCreatedAtDesc(String restaurantId);

    List<Order> findByRestaurantIdAndStatusOrderByCreatedAtDesc(String restaurantId, OrderStatus status);

    List<Order> findByDeliveryPartnerIdOrderByCreatedAtDesc(String deliveryPartnerId);

    List<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status);

    List<Order> findByStatusInOrderByCreatedAtDesc(Collection<OrderStatus> statuses);

    boolean existsByIdAndCustomerId(String id, String customerId);

    long countByCustomerIdAndStatus(String customerId, OrderStatus status);
}
