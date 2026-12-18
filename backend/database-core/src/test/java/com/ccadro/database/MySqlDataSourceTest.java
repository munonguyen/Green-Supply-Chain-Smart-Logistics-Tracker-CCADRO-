package com.ccadro.database;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.*;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

class MySqlDataSourceTest {
    @Test
    void nativeParametersPreserveUuidAndUtcTime() throws Exception {
        DataSource source = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement("INSERT")).thenReturn(statement);
        var wrapped = new MySqlDataSource(source).getConnection().prepareStatement("INSERT");
        UUID id = UUID.randomUUID();
        Instant instant = Instant.parse("2026-12-10T01:02:03.123456Z");
        wrapped.setObject(1, id);
        wrapped.setObject(2, instant);
        wrapped.setObject(3, null);
        verify(statement).setObject(1, id.toString());
        verify(statement).setObject(2, Timestamp.from(instant));
        verify(statement).setObject(3, null);
    }

    @Test
    void sqlErrorsKeepTheirOriginalType() throws Exception {
        DataSource source = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(source.getConnection()).thenReturn(connection);
        var original = new SQLIntegrityConstraintViolationException("duplicate", "23000");
        when(connection.prepareStatement("INSERT")).thenThrow(original);
        assertSame(
                original, assertThrows(SQLIntegrityConstraintViolationException.class, () -> new MySqlDataSource(source)
                        .getConnection()
                        .prepareStatement("INSERT")));
    }
}
