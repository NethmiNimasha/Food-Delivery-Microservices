package com.fooddelivery.order.entity;

import com.fooddelivery.common.event.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Aggregate root representing a customer food order and its lifecycle state.
 */
@Entity
@Table(
        name = "orders",
        indexes = {
                @Index(name = "idx_orders_customer", columnList = "customer_id"),
                @Index(name = "idx_orders_status", columnList = "status")
        }
)
public class Order {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = buildAllowedTransitions();
    private static final Set<OrderStatus> TERMINAL_STATUSES = EnumSet.of(
            OrderStatus.DELIVERED,
            OrderStatus.REJECTED,
            OrderStatus.CANCELLED
    );

    @Id
    @Column(name = "id", nullable = false, length = 64)
    private String id;

    @NotBlank
    @Size(max = 64)
    @Column(name = "customer_id", nullable = false, length = 64)
    private String customerId;

    @NotBlank
    @Size(max = 64)
    @Column(name = "restaurant_id", nullable = false, length = 64)
    private String restaurantId;

    @Size(max = 64)
    @Column(name = "delivery_partner_id", length = 64)
    private String deliveryPartnerId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 40)
    private OrderStatus status = OrderStatus.ORDER_PLACED;

    @NotNull
    @DecimalMin(value = "0.00")
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @NotNull
    @DecimalMin(value = "-90.0")
    @DecimalMax(value = "90.0")
    @Column(name = "delivery_latitude", nullable = false)
    private Double deliveryLatitude;

    @NotNull
    @DecimalMin(value = "-180.0")
    @DecimalMax(value = "180.0")
    @Column(name = "delivery_longitude", nullable = false)
    private Double deliveryLongitude;

    @NotBlank
    @Size(max = 255)
    @Column(name = "delivery_address", nullable = false, length = 255)
    private String deliveryAddress;

    @Valid
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Order() {
    }

    public Order(
            String customerId,
            String restaurantId,
            Double deliveryLatitude,
            Double deliveryLongitude,
            String deliveryAddress) {
        this.id = UUID.randomUUID().toString();
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.deliveryLatitude = deliveryLatitude;
        this.deliveryLongitude = deliveryLongitude;
        this.deliveryAddress = deliveryAddress;
        this.status = OrderStatus.ORDER_PLACED;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = OrderStatus.ORDER_PLACED;
        }
        if (!items.isEmpty()) {
            recalculateTotalAmount();
        } else if (totalAmount == null) {
            totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /**
     * Adds an item to this order, maintains the bidirectional link, and recalculates the order total.
     */
    public void addItem(OrderItem item) {
        Objects.requireNonNull(item, "Order item must not be null");
        items.add(item);
        item.setOrder(this);
        recalculateTotalAmount();
    }

    /**
     * Removes an item from this order, clears its back-reference, and recalculates the order total.
     */
    public void removeItem(OrderItem item) {
        Objects.requireNonNull(item, "Order item must not be null");
        if (items.remove(item)) {
            item.setOrder(null);
            recalculateTotalAmount();
        }
    }

    /**
     * Removes all items from this order and resets the total amount to zero.
     */
    public void clearItems() {
        for (OrderItem item : items) {
            item.setOrder(null);
        }
        items.clear();
        recalculateTotalAmount();
    }

    /**
     * Recomputes {@code totalAmount} from the current line items rounded to two decimal places.
     */
    public BigDecimal recalculateTotalAmount() {
        BigDecimal sum = items.stream()
                .map(OrderItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        this.totalAmount = sum;
        return sum;
    }

    /**
     * Checks whether transitioning from the current status to {@code targetStatus} is permitted.
     */
    public boolean canTransitionTo(OrderStatus targetStatus) {
        if (status == null || targetStatus == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(status, EnumSet.noneOf(OrderStatus.class)).contains(targetStatus);
    }

    /**
     * Transitions this order to {@code targetStatus} if the lifecycle transition is valid.
     *
     * @throws IllegalArgumentException if {@code targetStatus} is null
     * @throws IllegalStateException    if the transition from the current status is not permitted
     */
    public void transitionTo(OrderStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target order status must not be null");
        }
        if (!canTransitionTo(targetStatus)) {
            throw new IllegalStateException(
                    "Invalid order status transition from " + status + " to " + targetStatus);
        }
        this.status = targetStatus;
    }

    /**
     * Assigns a delivery partner and transitions the order to {@link OrderStatus#DELIVERY_PARTNER_ASSIGNED}.
     */
    public void assignDeliveryPartner(String deliveryPartnerId) {
        if (deliveryPartnerId == null || deliveryPartnerId.isBlank()) {
            throw new IllegalArgumentException("Delivery partner ID must not be blank");
        }
        transitionTo(OrderStatus.DELIVERY_PARTNER_ASSIGNED);
        this.deliveryPartnerId = deliveryPartnerId;
    }

    /**
     * Cancels this order if its current lifecycle status permits cancellation.
     *
     * @throws IllegalStateException if the order cannot be cancelled in its current status
     */
    public void cancel() {
        transitionTo(OrderStatus.CANCELLED);
    }

    public boolean isTerminal() {
        return status != null && TERMINAL_STATUSES.contains(status);
    }

    public boolean isCancellable() {
        return canTransitionTo(OrderStatus.CANCELLED);
    }

    private static Map<OrderStatus, Set<OrderStatus>> buildAllowedTransitions() {
        Map<OrderStatus, Set<OrderStatus>> transitions = new EnumMap<>(OrderStatus.class);
        transitions.put(OrderStatus.ORDER_PLACED, EnumSet.of(
                OrderStatus.RESTAURANT_ACCEPTED,
                OrderStatus.REJECTED,
                OrderStatus.CANCELLED
        ));
        transitions.put(OrderStatus.RESTAURANT_ACCEPTED, EnumSet.of(
                OrderStatus.PREPARING,
                OrderStatus.CANCELLED
        ));
        transitions.put(OrderStatus.PREPARING, EnumSet.of(
                OrderStatus.READY_FOR_PICKUP,
                OrderStatus.CANCELLED
        ));
        transitions.put(OrderStatus.READY_FOR_PICKUP, EnumSet.of(
                OrderStatus.DELIVERY_PARTNER_ASSIGNED,
                OrderStatus.CANCELLED
        ));
        transitions.put(OrderStatus.DELIVERY_PARTNER_ASSIGNED, EnumSet.of(
                OrderStatus.PICKED_UP,
                OrderStatus.CANCELLED
        ));
        transitions.put(OrderStatus.PICKED_UP, EnumSet.of(OrderStatus.OUT_FOR_DELIVERY));
        transitions.put(OrderStatus.OUT_FOR_DELIVERY, EnumSet.of(OrderStatus.DELIVERED));
        transitions.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        transitions.put(OrderStatus.REJECTED, EnumSet.noneOf(OrderStatus.class));
        transitions.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
        return Collections.unmodifiableMap(transitions);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public void setRestaurantId(String restaurantId) {
        this.restaurantId = restaurantId;
    }

    public String getDeliveryPartnerId() {
        return deliveryPartnerId;
    }

    public void setDeliveryPartnerId(String deliveryPartnerId) {
        this.deliveryPartnerId = deliveryPartnerId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount != null
                ? totalAmount.setScale(2, RoundingMode.HALF_UP)
                : null;
    }

    public Double getDeliveryLatitude() {
        return deliveryLatitude;
    }

    public void setDeliveryLatitude(Double deliveryLatitude) {
        this.deliveryLatitude = deliveryLatitude;
    }

    public Double getDeliveryLongitude() {
        return deliveryLongitude;
    }

    public void setDeliveryLongitude(Double deliveryLongitude) {
        this.deliveryLongitude = deliveryLongitude;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public void setItems(List<OrderItem> items) {
        if (items == this.items) {
            for (OrderItem item : this.items) {
                item.setOrder(this);
            }
            recalculateTotalAmount();
            return;
        }
        clearItems();
        if (items != null) {
            for (OrderItem item : items) {
                addItem(item);
            }
        }
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Order other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Order{"
                + "id='" + id + '\''
                + ", customerId='" + customerId + '\''
                + ", restaurantId='" + restaurantId + '\''
                + ", status=" + status
                + ", totalAmount=" + totalAmount
                + '}';
    }
}
