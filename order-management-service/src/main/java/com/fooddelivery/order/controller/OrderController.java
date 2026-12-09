package com.fooddelivery.order.controller;

import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.dto.CancelOrderRequest;
import com.fooddelivery.order.dto.CreateOrderRequest;
import com.fooddelivery.order.dto.OrderResponse;
import com.fooddelivery.order.dto.OrderStatusHistoryResponse;
import com.fooddelivery.order.dto.UpdateOrderStatusRequest;
import com.fooddelivery.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * REST API controller for customer food order operations.
 */
@Validated
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Endpoints for creating and managing customer food orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create a new food order")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid order request payload")
    })
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.createOrder(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Retrieve an order by ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order found"),
            @ApiResponse(responseCode = "400", description = "Invalid order ID"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable
            @NotBlank(message = "Order ID must not be blank")
            @Size(max = 64, message = "Order ID must not exceed 64 characters")
            String orderId) {
        return ResponseEntity.ok(orderService.getOrderById(orderId));
    }

    @GetMapping("/customer/{customerId}")
    @Operation(summary = "Retrieve orders placed by a customer")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orders retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid customer ID or status filter")
    })
    public ResponseEntity<List<OrderResponse>> getOrdersByCustomer(
            @PathVariable
            @NotBlank(message = "Customer ID must not be blank")
            @Size(max = 64, message = "Customer ID must not exceed 64 characters")
            String customerId,
            @RequestParam(required = false) OrderStatus status) {
        return ResponseEntity.ok(orderService.getOrdersByCustomer(customerId, status));
    }

    @GetMapping
    @Operation(summary = "List orders with optional status, restaurant, or delivery partner filters")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orders retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid query parameter")
    })
    public ResponseEntity<List<OrderResponse>> getOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false)
            @Size(max = 64, message = "Restaurant ID must not exceed 64 characters")
            String restaurantId,
            @RequestParam(required = false)
            @Size(max = 64, message = "Delivery partner ID must not exceed 64 characters")
            String deliveryPartnerId) {
        return ResponseEntity.ok(orderService.getOrders(status, restaurantId, deliveryPartnerId));
    }

    @PatchMapping("/{orderId}/status")
    @Operation(summary = "Update an order lifecycle status")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order status updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid order ID or status update payload"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "Invalid order status transition")
    })
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable
            @NotBlank(message = "Order ID must not be blank")
            @Size(max = 64, message = "Order ID must not exceed 64 characters")
            String orderId,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, request));
    }

    @PatchMapping("/{orderId}/cancel")
    @Operation(summary = "Cancel an order")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order cancelled successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid order ID or cancellation payload"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "Order cannot be cancelled in its current status")
    })
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable
            @NotBlank(message = "Order ID must not be blank")
            @Size(max = 64, message = "Order ID must not exceed 64 characters")
            String orderId,
            @Valid @RequestBody CancelOrderRequest request) {
        return ResponseEntity.ok(orderService.cancelOrder(orderId, request));
    }

    @GetMapping("/{orderId}/history")
    @Operation(summary = "Retrieve order status transition history")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order status history retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid order ID"),
            @ApiResponse(responseCode = "404", description = "Order not found")
    })
    public ResponseEntity<List<OrderStatusHistoryResponse>> getOrderStatusHistory(
            @PathVariable
            @NotBlank(message = "Order ID must not be blank")
            @Size(max = 64, message = "Order ID must not exceed 64 characters")
            String orderId) {
        return ResponseEntity.ok(orderService.getOrderStatusHistory(orderId));
    }
}
