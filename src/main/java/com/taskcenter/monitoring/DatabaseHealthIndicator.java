package com.taskcenter.monitoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class DatabaseHealthIndicator implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(DatabaseHealthIndicator.class);
    private static final int VALIDATION_TIMEOUT_SECONDS = 1;

    private final AtomicBoolean down = new AtomicBoolean();
    private final DataSource dataSource;

    public DatabaseHealthIndicator(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Health health() {
        try {
            // Hikari bounds acquisition by connection-timeout. The driver bounds validation.
            try (Connection connection = dataSource.getConnection()) {
                if (!connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
                    return unavailable();
                }
            }
            if (down.getAndSet(false)) {
                log.info("Database health restored");
            }
            return Health.up().build();
        } catch (SQLException ex) {
            return unavailable();
        }
    }

    private Health unavailable() {
        if (down.compareAndSet(false, true)) {
            log.warn("Database readiness check failed");
        }
        return Health.down().build();
    }
}
