package com.ccadro.database;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

import com.ccadro.database.utils.SqlValues;

/** Connector/J otherwise serializes UUID objects as Java binary data in untyped JDBC parameters. */
public final class MySqlDataSource extends DelegatingDataSource implements AutoCloseable {
    @Override
    public void close() throws Exception {
        if (getTargetDataSource() instanceof AutoCloseable closeable) closeable.close();
    }

    public MySqlDataSource(DataSource source) {
        super(source);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return adapt(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return adapt(super.getConnection(username, password));
    }

    private static Connection adapt(Connection target) {
        return (Connection) Proxy.newProxyInstance(
                MySqlDataSource.class.getClassLoader(), new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    try {
                        Object result = method.invoke(target, args);
                        if (result instanceof PreparedStatement statement) return statement(statement);
                        return result;
                    } catch (InvocationTargetException error) {
                        throw error.getCause();
                    }
                });
    }

    private static PreparedStatement statement(PreparedStatement target) {
        return (PreparedStatement) Proxy.newProxyInstance(
                MySqlDataSource.class.getClassLoader(),
                new Class<?>[] {target instanceof CallableStatement ? CallableStatement.class : PreparedStatement.class
                },
                (proxy, method, args) -> {
                    if (method.getName().equals("setObject") && args != null && args.length >= 2) {
                        args = args.clone();
                        args[1] = SqlValues.parameter(args[1]);
                    }
                    try {
                        return method.invoke(target, args);
                    } catch (InvocationTargetException error) {
                        throw error.getCause();
                    }
                });
    }
}
