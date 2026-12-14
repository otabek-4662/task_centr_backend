package com.taskcenter.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiError;
import com.taskcenter.service.AuthService;
import io.jsonwebtoken.ExpiredJwtException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

@Component
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public CustomAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException, ServletException {
        if (response.isCommitted()) {
            return;
        }

        boolean isExpired = Boolean.TRUE.equals(request.getAttribute("token_expired"))
                || request.getAttribute("jwt_exception") instanceof ExpiredJwtException;

        boolean channelRequired = Boolean.TRUE.equals(request.getAttribute(JwtAuthenticationFilter.CHANNEL_REQUIRED_ATTRIBUTE));
        int status = channelRequired ? HttpServletResponse.SC_FORBIDDEN : HttpServletResponse.SC_UNAUTHORIZED;
        String error = channelRequired ? "FORBIDDEN" : "UNAUTHORIZED";
        String errorCode = channelRequired ? AuthService.CHANNEL_REQUIRED : isExpired ? "TOKEN_EXPIRED" : error;
        String message = channelRequired ? AuthService.CHANNEL_REQUIRED_MESSAGE
                : isExpired ? "JWT token muddati tugagan" : "Autentifikatsiyadan o'tilmagan yoki token yaroqsiz";

        String path = request != null ? request.getRequestURI() : "";
        ApiError body = ApiError.builder()
                .timestamp(Instant.now())
                .status(status)
                .error(error)
                .message(message)
                .path(path)
                .success(false)
                .code(isExpired ? "TOKEN_EXPIRED" : error)
                .errorCode(errorCode)
                .build();

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }
}
