package com.fooddelivery.order.exception;

import com.fooddelivery.common.constant.HeaderNames;
import com.fooddelivery.common.dto.ErrorResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleValidationFormatsFieldAndGlobalErrors() throws NoSuchMethodException {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "createOrderRequest");
        bindingResult.addError(new FieldError("createOrderRequest", "customerId", "Customer ID is required"));
        bindingResult.addError(new ObjectError("createOrderRequest", "Cross-field check failed"));
        MethodParameter parameter = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyTarget", String.class), 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        MockHttpServletRequest request = mockRequest("POST", "/api/orders", "corr-val");
        ResponseEntity<ErrorResponse> response = handler.handleValidation(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message())
                .contains("customerId: Customer ID is required")
                .contains("createOrderRequest: Cross-field check failed");
        assertThat(response.getBody().correlationId()).isEqualTo("corr-val");
    }

    @Test
    void handleValidationUsesFallbackMessageWhenBindingResultHasNoErrors() throws NoSuchMethodException {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "req");
        MethodParameter parameter = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyTarget", String.class), 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        ResponseEntity<ErrorResponse> response = handler.handleValidation(
                ex, mockRequest("POST", "/api/orders", "corr-empty"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Validation failed for request payload");
    }

    @Test
    @SuppressWarnings("unchecked")
    void handleConstraintViolationFormatsViolationPaths() {
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("getOrderById.orderId");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("Order ID must not be blank");

        ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));
        ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(
                ex, mockRequest("GET", "/api/orders/ ", "corr-cv"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("getOrderById.orderId: Order ID must not be blank");
        assertThat(response.getBody().correlationId()).isEqualTo("corr-cv");
    }

    @Test
    void handleUnreadableMessageMissingParamTypeMismatchAndNotFound() {
        HttpMessageNotReadableException unreadable = new HttpMessageNotReadableException(
                "Bad JSON", mock(HttpInputMessage.class));
        ResponseEntity<ErrorResponse> unreadableResp = handler.handleUnreadableMessage(
                unreadable, mockRequest("POST", "/api/orders", "corr-json"));
        assertThat(unreadableResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unreadableResp.getBody().message()).isEqualTo("Malformed or unreadable JSON request payload");

        MissingServletRequestParameterException missingParam =
                new MissingServletRequestParameterException("status", "OrderStatus");
        ResponseEntity<ErrorResponse> missingResp = handler.handleMissingParam(
                missingParam, mockRequest("GET", "/api/orders", "corr-param"));
        assertThat(missingResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missingResp.getBody().message()).contains("status");

        MethodArgumentTypeMismatchException mismatch = new MethodArgumentTypeMismatchException(
                "INVALID", Enum.class, "status", null, new IllegalArgumentException("bad enum"));
        ResponseEntity<ErrorResponse> mismatchResp = handler.handleTypeMismatch(
                mismatch, mockRequest("GET", "/api/orders", "corr-mismatch"));
        assertThat(mismatchResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mismatchResp.getBody().message()).contains("status").contains("INVALID");

        ResponseEntity<ErrorResponse> notFoundResp = handler.handleOrderNotFound(
                new OrderNotFoundException("order-404"),
                mockRequest("GET", "/api/orders/order-404", "corr-404"));
        assertThat(notFoundResp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFoundResp.getBody().message()).isEqualTo("Order not found with id: order-404");
    }

    @Test
    void handleIllegalArgumentAndGenericExceptionMapToExpectedHttpStatuses() {
        ResponseEntity<ErrorResponse> badRequest = handler.handleIllegalArgument(
                new IllegalArgumentException("Invalid order ID"),
                mockRequest("GET", "/api/orders/ ", "corr-arg"));
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badRequest.getBody().message()).isEqualTo("Invalid order ID");

        ResponseEntity<ErrorResponse> internalError = handler.handleGeneric(
                new RuntimeException("Unexpected failure"),
                mockRequest("GET", "/api/orders", "corr-500"));
        assertThat(internalError.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(internalError.getBody().message()).isEqualTo("Unexpected failure");
    }

    private MockHttpServletRequest mockRequest(String method, String uri, String correlationId) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.addHeader(HeaderNames.CORRELATION_ID, correlationId);
        return request;
    }

    @SuppressWarnings("unused")
    private void dummyTarget(String value) {
    }
}
