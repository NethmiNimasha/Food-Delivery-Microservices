package com.fooddelivery.order.repository;

import com.fooddelivery.order.entity.Order;
import com.fooddelivery.order.entity.OrderItem;
import com.fooddelivery.order.entity.OrderStatusHistory;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.parser.PartTree;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class OrderRepositoryContractTest {

    @Test
    void orderRepositoryDerivedQueriesMatchOrderEntityProperties() {
        assertDerivedQueriesValid(OrderRepository.class, Order.class);
    }

    @Test
    void orderItemRepositoryDerivedQueriesMatchOrderItemEntityProperties() {
        assertDerivedQueriesValid(OrderItemRepository.class, OrderItem.class);
    }

    @Test
    void orderStatusHistoryRepositoryDerivedQueriesMatchEntityProperties() {
        assertDerivedQueriesValid(OrderStatusHistoryRepository.class, OrderStatusHistory.class);
    }

    private void assertDerivedQueriesValid(Class<?> repositoryInterface, Class<?> entityClass) {
        assertThat(JpaRepository.class.isAssignableFrom(repositoryInterface)).isTrue();
        Method[] methods = repositoryInterface.getDeclaredMethods();
        assertThat(methods).isNotEmpty();

        for (Method method : methods) {
            assertThatCode(() -> new PartTree(method.getName(), entityClass))
                    .as("Derived query method %s.%s should match %s properties",
                            repositoryInterface.getSimpleName(), method.getName(), entityClass.getSimpleName())
                    .doesNotThrowAnyException();
        }
    }
}
