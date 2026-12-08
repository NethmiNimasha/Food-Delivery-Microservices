package com.fooddelivery.order.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fooddelivery.common.event.OrderStatus;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for transitioning an order to a new lifecycle status.
 */
public record UpdateOrderStatusRequest(
        @NotNull(message = "Target order status is required")
        OrderStatus status,

        @NotBlank(message = "Changed-by actor is required")
        @Size(max = 64, message = "Changed-by actor must not exceed 64 characters")
        String changedBy,

        @Size(max = 255, message = "Reason must not exceed 255 characters")
        String reason,

        @Size(max = 64, message = "Delivery partner ID must not exceed 64 characters")
        String deliveryPartnerId
) {
    @JsonIgnore
    @AssertTrue(message = "Delivery partner ID is required when status is DELIVERY_PARTNER_ASSIGNED")
    public boolean isDeliveryPartnerPresentWhenAssigned() {
        if (status == OrderStatus.DELIVERY_PARTNER_ASSIGNED) {
            return deliveryPartnerId != null && !deliveryPartnerId.isBlank();
        }
        return true;
    }
}
