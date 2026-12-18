package com.ccadro.database.utils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Explicit CHAR UUID/UTC boundaries for native JDBC and scalar query results. */
public final class SqlValues {
    private SqlValues() {}

    public static UUID uuid(Object value) {
        if (value == null || value instanceof UUID) return (UUID) value;
        return UUID.fromString(value.toString());
    }

    public static UUID uuid(ResultSet row, String column) throws SQLException {
        return uuid(row.getString(column));
    }

    public static UUID uuid(ResultSet row, int column) throws SQLException {
        return uuid(row.getString(column));
    }

    public static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    public static Object parameter(Object value) {
        if (value instanceof UUID id) return id.toString();
        if (value instanceof Instant instant) return Timestamp.from(instant);
        return value;
    }

    public static Object[] parameters(Object[] values) {
        Object[] result = values.clone();
        for (int i = 0; i < result.length; i++) result[i] = parameter(result[i]);
        return result;
    }
}
