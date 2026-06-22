package com.carpooling.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

public final class ConnectionManager {
    private static final HikariDataSource DATA_SOURCE = createDataSource();

    private ConnectionManager() {}

    public static Connection getConnection() throws SQLException {
        return DATA_SOURCE.getConnection();
    }

    public static void close() {
        DATA_SOURCE.close();
    }

    private static HikariDataSource createDataSource() {
        Properties properties = loadProperties();
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(setting(properties, "db.url", "DB_URL"));
        config.setUsername(setting(properties, "db.username", "DB_USERNAME"));
        config.setPassword(setting(properties, "db.password", "DB_PASSWORD"));
        config.setDriverClassName("org.postgresql.Driver");
        config.setMaximumPoolSize(Integer.parseInt(properties.getProperty("db.pool.maximumPoolSize", "10")));
        config.setPoolName("carpooling-jdbc-pool");
        return new HikariDataSource(config);
    }

    private static String setting(Properties properties, String key, String environmentKey) {
        String systemValue = System.getProperty(key);
        if (systemValue != null && !systemValue.isBlank()) return systemValue;
        String environmentValue = System.getenv(environmentKey);
        if (environmentValue != null && !environmentValue.isBlank()) return environmentValue;
        return properties.getProperty(key);
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream stream = ConnectionManager.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (stream == null) throw new IllegalStateException("application.properties не найден");
            properties.load(stream);
            return properties;
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать application.properties", e);
        }
    }
}
