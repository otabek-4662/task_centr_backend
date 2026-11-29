package com.taskcenter.monitoring;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RequestLoggingFilterTest {

    @Test
    void slowSuccessWarnsAndServerFailureStillLogsError() throws Exception {
        RequestLoggingFilter filter = new RequestLoggingFilter();
        Logger logger = (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            var success = new MockHttpServletResponse();
            filter.doFilter(new MockHttpServletRequest("GET", "/example"), success, (request, response) -> {
                long finish = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1050);
                while (System.nanoTime() < finish) {
                    java.util.concurrent.locks.LockSupport.parkNanos(finish - System.nanoTime());
                }
            });
            assertEquals(200, success.getStatus());
            assertNotNull(success.getHeader("X-Request-ID"));

            var error = new MockHttpServletResponse();
            filter.doFilter(new MockHttpServletRequest("GET", "/example"), error,
                    (request, response) -> error.setStatus(500));
            assertEquals(Level.WARN, logs.list.get(0).getLevel());
            assertEquals(Level.ERROR, logs.list.get(1).getLevel());
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }
}
