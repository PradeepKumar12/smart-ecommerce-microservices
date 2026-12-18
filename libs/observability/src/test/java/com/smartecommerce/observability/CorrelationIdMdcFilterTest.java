package com.smartecommerce.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdMdcFilterTest {
    private final CorrelationIdMdcFilter filter = new CorrelationIdMdcFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void exposesCorrelationIdToLogsAndResponseThenClearsIt() throws Exception {
        String correlationId = "22222222-2222-2222-2222-222222222222";
        var request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdMdcFilter.HEADER_NAME, correlationId);
        var response = new MockHttpServletResponse();
        String[] observedCorrelationId = new String[1];
        String[] observedRequestHeader = new String[1];

        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            observedCorrelationId[0] = MDC.get(CorrelationIdMdcFilter.MDC_KEY);
            observedRequestHeader[0] = ((HttpServletRequest) servletRequest)
                    .getHeader(CorrelationIdMdcFilter.HEADER_NAME);
        });

        assertEquals(correlationId, observedCorrelationId[0]);
        assertEquals(correlationId, observedRequestHeader[0]);
        assertEquals(correlationId, response.getHeader(CorrelationIdMdcFilter.HEADER_NAME));
        assertNull(MDC.get(CorrelationIdMdcFilter.MDC_KEY));
    }

    @Test
    void replacesMalformedCorrelationIdBeforeLoggingIt() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdMdcFilter.HEADER_NAME, "not-a-uuid");
        var response = new MockHttpServletResponse();
        String[] observedCorrelationId = new String[1];
        String[] observedRequestHeader = new String[1];

        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            observedCorrelationId[0] = MDC.get(CorrelationIdMdcFilter.MDC_KEY);
            observedRequestHeader[0] = ((HttpServletRequest) servletRequest)
                    .getHeader(CorrelationIdMdcFilter.HEADER_NAME);
        });

        assertEquals(response.getHeader(CorrelationIdMdcFilter.HEADER_NAME), observedCorrelationId[0]);
        assertEquals(observedCorrelationId[0], observedRequestHeader[0]);
        assertNotNull(observedCorrelationId[0]);
        assertEquals(observedCorrelationId[0], UUID.fromString(observedCorrelationId[0]).toString());
    }
}
