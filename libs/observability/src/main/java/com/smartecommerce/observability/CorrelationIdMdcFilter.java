package com.smartecommerce.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.IOException;
import java.util.Collections;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

public class CorrelationIdMdcFilter extends OncePerRequestFilter {
    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String previousCorrelationId = MDC.get(MDC_KEY);
        String correlationId = canonicalUuid(request.getHeader(HEADER_NAME));
        response.setHeader(HEADER_NAME, correlationId);
        MDC.put(MDC_KEY, correlationId);
        try {
            HttpServletRequest correlatedRequest = new HttpServletRequestWrapper(request) {
                @Override
                public String getHeader(String name) {
                    return HEADER_NAME.equalsIgnoreCase(name)
                            ? correlationId : super.getHeader(name);
                }

                @Override
                public java.util.Enumeration<String> getHeaders(String name) {
                    return HEADER_NAME.equalsIgnoreCase(name)
                            ? Collections.enumeration(java.util.List.of(correlationId))
                            : super.getHeaders(name);
                }
            };
            filterChain.doFilter(correlatedRequest, response);
        } finally {
            if (previousCorrelationId == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, previousCorrelationId);
            }
        }
    }

    private static String canonicalUuid(String value) {
        if (value != null && value.length() == 36) {
            try {
                String canonical = UUID.fromString(value).toString();
                if (canonical.equalsIgnoreCase(value)) {
                    return canonical;
                }
            } catch (IllegalArgumentException ignored) {
                // Replace malformed client-provided IDs rather than putting them in logs.
            }
        }
        return UUID.randomUUID().toString();
    }
}
