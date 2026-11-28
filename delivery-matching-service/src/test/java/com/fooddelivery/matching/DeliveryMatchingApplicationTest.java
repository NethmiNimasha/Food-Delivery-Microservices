package com.fooddelivery.matching;

import com.fooddelivery.matching.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryMatchingApplicationTest {

    @Test
    void globalExceptionHandlerFormatsConflictResponse() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/delivery-matching/501/accept");
        request.addHeader("X-Correlation-Id", "corr-789");

        var response = handler.handleIllegalState(new IllegalStateException("Assignment expired"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().correlationId()).isEqualTo("corr-789");
    }
}
