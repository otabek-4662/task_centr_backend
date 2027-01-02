package com.taskcenter.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLTransientConnectionException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;

/** HTTP response for a transient database connection acquisition failure. */
public final class DatabaseUnavailable {
    public static final String CODE = "DB_TEMPORARILY_UNAVAILABLE";
    public static final long RETRY_AFTER_SECONDS = 2;

    private DatabaseUnavailable() {}

    public static boolean isAcquisitionTimeout(Throwable failure) {
        boolean acquiring = false;
        for (int depth = 0; failure != null && depth < 16; depth++, failure = failure.getCause()) {
            if (acquiring && failure instanceof SQLTransientConnectionException) return true;
            if (failure instanceof CannotGetJdbcConnectionException
                    || failure instanceof CannotCreateTransactionException) acquiring = true;
        }
        return false;
    }

    public static ApiError body(String path) {
        ApiError error = ApiError.of(503, CODE, "Server vaqtincha band. Birozdan keyin qayta urinib ko‘ring.", path);
        error.setError("SERVICE_UNAVAILABLE");
        error.setRetryAfterSeconds(RETRY_AFTER_SECONDS);
        return error;
    }

    public static void write(HttpServletRequest request, HttpServletResponse response, ObjectMapper mapper)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(RETRY_AFTER_SECONDS));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getWriter(), body(request.getRequestURI()));
    }
}
