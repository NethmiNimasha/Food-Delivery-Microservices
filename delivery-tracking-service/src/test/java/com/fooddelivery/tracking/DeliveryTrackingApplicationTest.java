package com.fooddelivery.tracking;

import com.fooddelivery.tracking.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryTrackingApplicationTest {

    @Test
    void globalExceptionHandlerFormatsConflictResponse() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/delivery-tracking/p-1/location");
        request.addHeader("X-Correlation-Id", "corr-999");

        var response = handler.handleIllegalState(new IllegalStateException("Location stale"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().correlationId()).isEqualTo("corr-999");
    }
}
