package com.carpooling.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class SchemaInitializer {
    private SchemaInitializer() {}

    public static void initialize() throws SQLException {
        String sql;
        try (InputStream stream = SchemaInitializer.class.getClassLoader().getResourceAsStream("schema.sql")) {
            if (stream == null) throw new IllegalStateException("schema.sql не найден");
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать schema.sql", e);
        }
        try (Connection connection = ConnectionManager.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
