package com.calm.backend.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class TraceLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceLoggingFilter.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        long startedAt = System.currentTimeMillis();
        String traceId = request.getHeader("X-Trace-Id");
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        response.setHeader("X-Trace-Id", traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            long cost = System.currentTimeMillis() - startedAt;
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("ts", Instant.now().toString());
            payload.put("traceId", traceId);
            payload.put("spanId", "entry");
            payload.put("tenantId", request.getHeader("X-Tenant-Id") == null ? "default" : request.getHeader("X-Tenant-Id"));
            payload.put("orgId", request.getHeader("X-Org-Id") == null ? "default" : request.getHeader("X-Org-Id"));
            payload.put("userId", request.getHeader("X-User-Id") == null ? "anonymous" : request.getHeader("X-User-Id"));
            payload.put("module", "api");
            payload.put("eventCode", request.getMethod() + "_" + request.getRequestURI());
            payload.put("result", response.getStatus() < 400 ? "SUCCESS" : "FAIL");
            payload.put("costMs", cost);
            payload.put("riskLevel", request.getHeader("X-Risk-Level") == null ? "LOW" : request.getHeader("X-Risk-Level"));
            payload.put("status", response.getStatus());
            LOGGER.info(toJson(payload));
        }
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            return payload.toString();
        }
    }
}

