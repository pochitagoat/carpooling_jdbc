package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Point;
import com.carpooling.util.ValidationUtil;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PointDao {
    private static final String SELECT =
            "SELECT id,ride_id,arrival_time,title,latitude,longitude,priority FROM carpooling.points";

    public List<Point> findAll() throws SQLException {
        return query(SELECT + " ORDER BY ride_id, priority", null);
    }

    public List<Point> findByRideId(int rideId) throws SQLException {
        return query(SELECT + " WHERE ride_id=? ORDER BY priority", rideId);
    }

    public Optional<Point> findById(int id) throws SQLException {
        return query(SELECT + " WHERE id=?", id).stream().findFirst();
    }

    public Point insert(int rideId, String title, OffsetDateTime arrivalTime,
                        BigDecimal latitude, BigDecimal longitude) throws SQLException {
        ValidationUtil.requirePositive(rideId, "ID поездки");
        String normalizedTitle = validatePointData(title, arrivalTime, latitude, longitude);

        try (Connection connection = ConnectionManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                RideInterval ride = requireRide(connection, rideId);
                validateArrivalTime(ride, arrivalTime);
                ensureArrivalTimeAvailable(connection, rideId, arrivalTime, null);

                int pointId;
                String sql = "INSERT INTO carpooling.points" + "(ride_id,arrival_time,title,latitude,longitude,priority) VALUES(?,?,?,?,?,0)";
                try (PreparedStatement statement = connection.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, rideId);
                    statement.setObject(2, arrivalTime);
                    statement.setString(3, normalizedTitle);
                    statement.setBigDecimal(4, latitude);
                    statement.setBigDecimal(5, longitude);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Не получен ID точки маршрута");
                        pointId = keys.getInt(1);
                    }
                }

                reorderPoints(connection, rideId);
                Point point = findById(connection, pointId)
                        .orElseThrow(() -> new SQLException("Созданная точка не найдена: " + pointId));
                connection.commit();
                return point;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public Point update(int pointId, String title, OffsetDateTime arrivalTime,
                        BigDecimal latitude, BigDecimal longitude) throws SQLException {
        ValidationUtil.requirePositive(pointId, "ID точки");
        String normalizedTitle = validatePointData(title, arrivalTime, latitude, longitude);

        try (Connection connection = ConnectionManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Point existing = findById(connection, pointId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Точка маршрута не найдена: " + pointId));
                RideInterval ride = requireRide(connection, existing.rideId());
                validateArrivalTime(ride, arrivalTime);
                ensureArrivalTimeAvailable(
                        connection, existing.rideId(), arrivalTime, pointId);

                String sql = "UPDATE carpooling.points SET " + "title=?,arrival_time=?,latitude=?,longitude=? WHERE id=?";
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setString(1, normalizedTitle);
                    statement.setObject(2, arrivalTime);
                    statement.setBigDecimal(3, latitude);
                    statement.setBigDecimal(4, longitude);
                    statement.setInt(5, pointId);
                    statement.executeUpdate();
                }

                reorderPoints(connection, existing.rideId());
                Point updated = findById(connection, pointId)
                        .orElseThrow(() -> new SQLException("Обновленная точка не найдена: " + pointId));
                connection.commit();
                return updated;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public boolean delete(int pointId) throws SQLException {
        ValidationUtil.requirePositive(pointId, "ID точки");
        try (Connection connection = ConnectionManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Optional<Point> point = findById(connection, pointId);
                if (point.isEmpty()) {
                    connection.rollback();
                    return false;
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM carpooling.points WHERE id=?")) {
                    statement.setInt(1, pointId);
                    statement.executeUpdate();
                }
                reorderPoints(connection, point.get().rideId());
                connection.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private List<Point> query(String sql, Integer parameter) throws SQLException {
        List<Point> result = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (parameter != null) statement.setInt(1, parameter);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) result.add(map(rs));
            }
        }
        return result;
    }

    private static Optional<Point> findById(Connection connection, int pointId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SELECT + " WHERE id=?")) {
            statement.setInt(1, pointId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private static RideInterval requireRide(Connection connection, int rideId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT start_time,end_time FROM carpooling.rides WHERE id=?")) {
            statement.setInt(1, rideId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Поездка не найдена: " + rideId);
                return new RideInterval(
                        rs.getObject("start_time", OffsetDateTime.class),
                        rs.getObject("end_time", OffsetDateTime.class));
            }
        }
    }

    private static String validatePointData(String title, OffsetDateTime arrivalTime,
                                            BigDecimal latitude, BigDecimal longitude) {
        String normalizedTitle = ValidationUtil.requireText(title, "Название города");
        if (arrivalTime == null) {
            throw new IllegalArgumentException("Дата и время прибытия обязательны");
        }
        ValidationUtil.validateCoordinates(latitude, longitude);
        return normalizedTitle;
    }

    private static void validateArrivalTime(RideInterval ride, OffsetDateTime arrivalTime) {
        if (arrivalTime.isBefore(ride.startTime()) || arrivalTime.isAfter(ride.endTime())) {
            throw new IllegalArgumentException(
                    "Дата прибытия должна находиться между началом и окончанием поездки");
        }
    }

    private static void ensureArrivalTimeAvailable(Connection connection, int rideId,
                                                   OffsetDateTime arrivalTime,
                                                   Integer excludedPointId) throws SQLException {
        String condition = "SELECT 1 FROM carpooling.points WHERE ride_id=? AND arrival_time=?";
        if (excludedPointId != null) condition += " AND id<>?";
        String sql = "SELECT EXISTS(" + condition + ")";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, rideId);
            statement.setObject(2, arrivalTime);
            if (excludedPointId != null) statement.setInt(3, excludedPointId);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                if (rs.getBoolean(1)) {
                    throw new IllegalArgumentException(
                            "В поездке уже есть точка с такой датой прибытия");
                }
            }
        }
    }

    private static void reorderPoints(Connection connection, int rideId) throws SQLException {
        List<Integer> pointIds = new ArrayList<>();
        String selectSql = "SELECT id FROM carpooling.points WHERE ride_id=? ORDER BY arrival_time,id";
        try (PreparedStatement statement = connection.prepareStatement(selectSql)) {
            statement.setInt(1, rideId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) pointIds.add(rs.getInt("id"));
            }
        }

        String updateSql = "UPDATE carpooling.points SET priority=? WHERE id=?";
        try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
            for (short priority = 0; priority < pointIds.size(); priority++) {
                statement.setShort(1, priority);
                statement.setInt(2, pointIds.get(priority));
                statement.executeUpdate();
            }
        }
    }

    private static Point map(ResultSet rs) throws SQLException {
        return new Point(
                rs.getInt("id"),
                rs.getInt("ride_id"),
                rs.getObject("arrival_time", OffsetDateTime.class),
                rs.getString("title"),
                rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"),
                rs.getShort("priority"));
    }

    private record RideInterval(OffsetDateTime startTime, OffsetDateTime endTime) {}
}
