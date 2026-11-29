package com.taskcenter.monitoring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthProbeTest {
    @Autowired
    private MockMvc mvc;

    @MockBean
    private DatabaseHealthIndicator database;

    @Test
    void onlyReadinessTracksDatabaseOutageAndRecovery() throws Exception {
        when(database.getHealth(anyBoolean())).thenReturn(Health.up().build(), Health.down().build(), Health.up().build());

        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        verify(database, times(3)).getHealth(anyBoolean());
    }

    @Test
    void sockJsInfoEndpointRemainsAvailable() throws Exception {
        mvc.perform(get("/ws/info")).andExpect(status().isOk());
    }

    @Test
    void jdbcValidationUsesTimeoutAndReleasesConnection() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(dataSource.getConnection()).thenThrow(new SQLTimeoutException()).thenReturn(connection);
        when(connection.isValid(1)).thenReturn(false, true);
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(dataSource);

        assertEquals(Health.down().build(), indicator.health());
        assertEquals(Health.down().build(), indicator.health());
        assertEquals(Health.up().build(), indicator.health());
        verify(connection, times(2)).close();
    }
}
