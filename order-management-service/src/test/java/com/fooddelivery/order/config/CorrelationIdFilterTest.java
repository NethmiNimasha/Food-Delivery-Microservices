package com.fooddelivery.order.config;

import com.fooddelivery.common.constant.HeaderNames;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Mock
    private FilterChain filterChain;

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void preservesProvidedCorrelationIdAndClearsMdcAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders/1");
        request.addHeader(HeaderNames.CORRELATION_ID, "corr-incoming-99");
        MockHttpServletResponse response = new MockHttpServletResponse();

        doAnswer(invocation -> {
            assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("corr-incoming-99");
            return null;
        }).when(filterChain).doFilter(request, response);

        filter.doFilter(request, response, filterChain);

        assertThat(response.getHeader(HeaderNames.CORRELATION_ID)).isEqualTo("corr-incoming-99");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void generatesUuidCorrelationIdWhenHeaderMissingOrBlankAndCleansUpOnException() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/orders");
        request.addHeader(HeaderNames.CORRELATION_ID, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        doThrow(new ServletException("Downstream failure")).when(filterChain).doFilter(request, response);

        assertThatThrownBy(() -> filter.doFilter(request, response, filterChain))
                .isInstanceOf(ServletException.class);

        String generatedHeader = response.getHeader(HeaderNames.CORRELATION_ID);
        assertThat(generatedHeader).isNotBlank();
        assertThat(UUID.fromString(generatedHeader)).isNotNull();
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}
