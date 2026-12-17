package com.ccadro.identity.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.ccadro.identity.repository.custom.SystemStatusRepositoryCustomImpl;
import com.ccadro.identity.service.SystemStatusService;

class SystemStatusControllerTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final MockMvc mvc = standaloneSetup(
                    new SystemStatusController(new SystemStatusService(new SystemStatusRepositoryCustomImpl(jdbc))))
            .build();

    @Test
    void healthyDatabaseKeepsTheExistingJsonShapeAnd200Status() throws Exception {
        when(jdbc.queryForObject(anyString(), eq(String.class))).thenReturn("MySQL fixture SRID=4326");
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.dependencies.mysqlSpatial").value("UP"))
                .andExpect(jsonPath("$.databaseVersion").value("MySQL fixture SRID=4326"))
                .andExpect(jsonPath("$.httpStatusCode").doesNotExist());
    }

    @Test
    void unavailableDatabaseKeepsThe503StatusAndRedactedDetails() throws Exception {
        when(jdbc.queryForObject(anyString(), eq(String.class)))
                .thenThrow(new DataAccessResourceFailureException("private connection details"));
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.databaseVersion").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.httpStatusCode").doesNotExist());
    }
}
