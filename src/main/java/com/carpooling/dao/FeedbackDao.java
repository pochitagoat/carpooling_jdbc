package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Feedback;
import com.carpooling.util.ValidationUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class FeedbackDao {
    private static final String SELECT = "SELECT id,ride_id,sender_passenger_id,sender_driver_id,recipient_passenger_id,recipient_driver_id,rating FROM carpooling.feedbacks";

    public List<Feedback> findAll() throws SQLException {
        List<Feedback> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(SELECT + " ORDER BY id")) { while (rs.next()) result.add(map(rs)); }
        return result;
    }

    public Optional<Feedback> findById(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Feedback passengerToDriver(int rideId, int passengerId, int driverId, int rating) throws SQLException {
        ValidationUtil.requirePositive(passengerId, "ID пассажира");
        ValidationUtil.requirePositive(driverId, "ID водителя");
        return insertValidated(rideId, passengerId, null, null, driverId, rating,
                "Пассажир уже оставил отзыв водителю по этой поездке");
    }

    public Feedback driverToPassenger(int rideId, int driverId, int passengerId, int rating) throws SQLException {
        ValidationUtil.requirePositive(driverId, "ID водителя");
        ValidationUtil.requirePositive(passengerId, "ID пассажира");
        return insertValidated(rideId, null, driverId, passengerId, null, rating,
                "Водитель уже оставил отзыв пассажиру по этой поездке");
    }

    public boolean updateRating(int id, int rating) throws SQLException {
        ValidationUtil.requirePositive(id, "ID отзыва");
        ValidationUtil.validateRating(rating);
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("UPDATE carpooling.feedbacks SET rating=? WHERE id=?")) {
            s.setInt(1, rating);
            s.setInt(2, id);
            return s.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.feedbacks WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }

    private Feedback insertValidated(int rideId, Integer senderPassengerId, Integer senderDriverId,
                                     Integer recipientPassengerId, Integer recipientDriverId, int rating,
                                     String duplicateMessage) throws SQLException {
        ValidationUtil.requirePositive(rideId, "ID поездки"); ValidationUtil.validateRating(rating);
        int passengerId = senderPassengerId != null ? senderPassengerId : recipientPassengerId;
        int driverId = senderDriverId != null ? senderDriverId : recipientDriverId;
        try (Connection c = ConnectionManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                requireExists(c, "rides", rideId, "Поездка");
                requireExists(c, "passengers", passengerId, "Пассажир");
                requireExists(c, "drivers", driverId, "Водитель");
                validateParticipants(c, rideId, passengerId, driverId);
                ensureNoDuplicate(c, rideId, senderPassengerId, senderDriverId,
                        recipientPassengerId, recipientDriverId, duplicateMessage);
                Feedback feedback = new Feedback(null, rideId, senderPassengerId, senderDriverId, recipientPassengerId, recipientDriverId, rating);
                try (PreparedStatement s = c.prepareStatement("INSERT INTO carpooling.feedbacks(ride_id,sender_passenger_id,sender_driver_id,recipient_passenger_id,recipient_driver_id,rating) VALUES(?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    s.setInt(1, rideId); setNullable(s, 2, senderPassengerId); setNullable(s, 3, senderDriverId);
                    setNullable(s, 4, recipientPassengerId); setNullable(s, 5, recipientDriverId); s.setInt(6, rating); s.executeUpdate();
                    try (ResultSet keys = s.getGeneratedKeys()) { if (!keys.next()) throw new SQLException("Не получен ID отзыва"); feedback = feedback.withId(keys.getInt(1)); }
                }
                c.commit(); return feedback;
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    private static void validateParticipants(Connection c, int rideId, int passengerId, int driverId) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT driver_id FROM carpooling.rides WHERE id=?")) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Поездка не найдена: " + rideId);
                if (rs.getInt(1) != driverId) throw new IllegalArgumentException("Указанный водитель не является водителем этой поездки");
            }
        }

        String bookingSql = "SELECT EXISTS(SELECT 1 FROM carpooling.bookings " +
                "WHERE ride_id=? AND passenger_id=? AND is_active=true)";
        try (PreparedStatement s = c.prepareStatement(bookingSql)) {
            s.setInt(1, rideId);
            s.setInt(2, passengerId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                if (!rs.getBoolean(1)) {
                    throw new IllegalArgumentException("У пассажира нет активной брони на эту поездку");
                }
            }
        }
    }

    private static void requireExists(Connection c, String table, int id, String title) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT 1 FROM carpooling." + table + " WHERE id=?")) {
            s.setInt(1, id);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException(title + " не найден: " + id);
            }
        }
    }

    private static void ensureNoDuplicate(Connection c, int rideId, Integer sp, Integer sd,
                                          Integer rp, Integer rd, String duplicateMessage) throws SQLException {
        boolean passengerToDriver = sp != null;
        String condition = passengerToDriver
                ? "SELECT 1 FROM carpooling.feedbacks WHERE ride_id=? AND sender_passenger_id=? AND recipient_driver_id=?"
                : "SELECT 1 FROM carpooling.feedbacks WHERE ride_id=? AND sender_driver_id=? AND recipient_passenger_id=?";
        String sql = "SELECT EXISTS(" + condition + ")";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            s.setInt(2, passengerToDriver ? sp : sd);
            s.setInt(3, passengerToDriver ? rd : rp);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                if (rs.getBoolean(1)) throw new IllegalStateException(duplicateMessage);
            }
        }
    }

    private static void setNullable(PreparedStatement s, int index, Integer value) throws SQLException {
        if (value == null) s.setNull(index, Types.INTEGER); else s.setInt(index, value);
    }

    private static Integer nullable(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column); return rs.wasNull() ? null : value;
    }

    private static Feedback map(ResultSet rs) throws SQLException {
        return new Feedback(rs.getInt("id"), rs.getInt("ride_id"), nullable(rs, "sender_passenger_id"),
                nullable(rs, "sender_driver_id"), nullable(rs, "recipient_passenger_id"),
                nullable(rs, "recipient_driver_id"), rs.getInt("rating"));
    }
}
