package com.fooddelivery.restaurant;

import com.fooddelivery.restaurant.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RestaurantManagementApplicationTest {

    @Test
    void globalExceptionHandlerFormatsConflictResponse() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/restaurant-orders/101/accept");
        request.addHeader("X-Correlation-Id", "corr-456");

        var response = handler.handleIllegalState(new IllegalStateException("Already accepted"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().correlationId()).isEqualTo("corr-456");
    }
}
