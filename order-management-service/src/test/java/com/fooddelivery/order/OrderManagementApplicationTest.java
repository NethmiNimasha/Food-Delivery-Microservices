package com.fooddelivery.order;

import com.fooddelivery.order.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class OrderManagementApplicationTest {

    @Test
    void globalExceptionHandlerFormatsConflictResponse() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/orders/101/cancel");
        request.addHeader("X-Correlation-Id", "corr-123");

        var response = handler.handleIllegalState(new IllegalStateException("Cannot cancel"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().correlationId()).isEqualTo("corr-123");
    }
}
