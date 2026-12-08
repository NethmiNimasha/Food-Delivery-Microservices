package com.fooddelivery.order.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.event.OrderStatus;
import com.fooddelivery.order.dto.CreateOrderRequest;
import com.fooddelivery.order.dto.OrderItemRequest;
import com.fooddelivery.order.dto.OrderItemResponse;
import com.fooddelivery.order.dto.OrderResponse;
import com.fooddelivery.order.exception.GlobalExceptionHandler;
import com.fooddelivery.order.exception.OrderNotFoundException;
import com.fooddelivery.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(GlobalExceptionHandler.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OrderService orderService;

    @Test
    void createOrderReturnsCreatedResponseWithLocationAndCorrelationHeader() throws Exception {
        CreateOrderRequest request = new CreateOrderRequest(
                "cust-101",
                "rest-202",
                6.9271,
                79.8612,
                "123 Galle Road, Colombo",
                List.of(new OrderItemRequest("menu-1", "Chicken Kottu", 2, new BigDecimal("1250.00"))));

        Instant now = Instant.parse("2026-12-01T10:30:00Z");
        OrderResponse response = new OrderResponse(
                "order-101",
                "cust-101",
                "rest-202",
                null,
                OrderStatus.ORDER_PLACED,
                new BigDecimal("2500.00"),
                6.9271,
                79.8612,
                "123 Galle Road, Colombo",
                List.of(new OrderItemResponse(
                        1L, "menu-1", "Chicken Kottu", 2, new BigDecimal("1250.00"), new BigDecimal("2500.00"))),
                now,
                now);

        when(orderService.createOrder(any(CreateOrderRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/orders")
                        .header(HeaderNames.CORRELATION_ID, "corr-order-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/orders/order-101"))
                .andExpect(header().string(HeaderNames.CORRELATION_ID, "corr-order-1"))
                .andExpect(jsonPath("$.id").value("order-101"))
                .andExpect(jsonPath("$.customerId").value("cust-101"))
                .andExpect(jsonPath("$.restaurantId").value("rest-202"))
                .andExpect(jsonPath("$.status").value("ORDER_PLACED"))
                .andExpect(jsonPath("$.totalAmount").value(2500.00))
                .andExpect(jsonPath("$.items[0].menuItemId").value("menu-1"))
                .andExpect(jsonPath("$.items[0].subtotal").value(2500.00));

        verify(orderService).createOrder(any(CreateOrderRequest.class));
    }

    @Test
    void createOrderReturnsBadRequestWhenValidationFails() throws Exception {
        CreateOrderRequest invalidRequest = new CreateOrderRequest(
                "",
                "rest-202",
                95.0,
                79.8612,
                "",
                List.of());

        mockMvc.perform(post("/api/orders")
                        .header(HeaderNames.CORRELATION_ID, "corr-invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.correlationId").value("corr-invalid"))
                .andExpect(jsonPath("$.path").value("/api/orders"));

        verifyNoInteractions(orderService);
    }

    @Test
    void getOrderByIdReturnsOrderWhenPresent() throws Exception {
        OrderResponse response = sampleOrderResponse("order-101", "cust-101", OrderStatus.PREPARING);
        when(orderService.getOrderById("order-101")).thenReturn(response);

        mockMvc.perform(get("/api/orders/order-101")
                        .header(HeaderNames.CORRELATION_ID, "corr-get-1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HeaderNames.CORRELATION_ID, "corr-get-1"))
                .andExpect(jsonPath("$.id").value("order-101"))
                .andExpect(jsonPath("$.status").value("PREPARING"))
                .andExpect(jsonPath("$.items[0].menuItemId").value("menu-1"));

        verify(orderService).getOrderById("order-101");
    }

    @Test
    void getOrderByIdReturnsNotFoundWhenOrderDoesNotExist() throws Exception {
        when(orderService.getOrderById("missing-1")).thenThrow(new OrderNotFoundException("missing-1"));

        mockMvc.perform(get("/api/orders/missing-1")
                        .header(HeaderNames.CORRELATION_ID, "corr-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Order not found with id: missing-1"))
                .andExpect(jsonPath("$.correlationId").value("corr-missing"))
                .andExpect(jsonPath("$.path").value("/api/orders/missing-1"));
    }

    @Test
    void getOrdersByCustomerReturnsOrdersAndSupportsStatusFilter() throws Exception {
        OrderResponse response = sampleOrderResponse("order-101", "cust-101", OrderStatus.PREPARING);
        when(orderService.getOrdersByCustomer("cust-101", OrderStatus.PREPARING)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/orders/customer/cust-101")
                        .param("status", "PREPARING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("order-101"))
                .andExpect(jsonPath("$[0].customerId").value("cust-101"));

        verify(orderService).getOrdersByCustomer("cust-101", OrderStatus.PREPARING);
    }

    @Test
    void getOrdersReturnsFilteredOrdersAndRejectsInvalidStatusEnum() throws Exception {
        OrderResponse response = sampleOrderResponse("order-202", "cust-202", OrderStatus.READY_FOR_PICKUP);
        when(orderService.getOrders(OrderStatus.READY_FOR_PICKUP, "rest-202", null))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/api/orders")
                        .param("status", "READY_FOR_PICKUP")
                        .param("restaurantId", "rest-202"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("order-202"));

        mockMvc.perform(get("/api/orders")
                        .param("status", "NOT_A_STATUS")
                        .header(HeaderNames.CORRELATION_ID, "corr-bad-enum"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.correlationId").value("corr-bad-enum"));
    }

    @Test
    void createOrderReturnsBadRequestForMalformedJsonAndNullItemElements() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header(HeaderNames.CORRELATION_ID, "corr-malformed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or unreadable JSON request payload"))
                .andExpect(jsonPath("$.correlationId").value("corr-malformed"));

        String nullItemPayload = """
                {
                  "customerId": "cust-101",
                  "restaurantId": "rest-202",
                  "deliveryLatitude": 6.9271,
                  "deliveryLongitude": 79.8612,
                  "deliveryAddress": "123 Galle Road",
                  "items": [null]
                }
                """;
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullItemPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(orderService);
    }

    @Test
    void retrievalEndpointsRejectBlankOrOversizedParameters() throws Exception {
        mockMvc.perform(get("/api/orders/ ")
                        .header(HeaderNames.CORRELATION_ID, "corr-blank-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.correlationId").value("corr-blank-id"));

        mockMvc.perform(get("/api/orders")
                        .param("restaurantId", "r".repeat(65)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(orderService);
    }

    private OrderResponse sampleOrderResponse(String orderId, String customerId, OrderStatus status) {
        Instant now = Instant.parse("2026-12-03T09:00:00Z");
        return new OrderResponse(
                orderId,
                customerId,
                "rest-202",
                null,
                status,
                new BigDecimal("2500.00"),
                6.9271,
                79.8612,
                "123 Galle Road, Colombo",
                List.of(new OrderItemResponse(
                        1L, "menu-1", "Chicken Kottu", 2, new BigDecimal("1250.00"), new BigDecimal("2500.00"))),
                now,
                now);
    }
}
