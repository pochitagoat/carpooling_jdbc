package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Ride;
import com.carpooling.util.ValidationUtil;

import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RideDao {
    private static final String SELECT = "SELECT id, driver_id, start_time, end_time FROM carpooling.rides";

    public List<Ride> findAll() throws SQLException {
        List<Ride> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(SELECT + " ORDER BY start_time")) { while (rs.next()) result.add(map(rs)); }
        return result;
    }

    public Optional<Ride> findById(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Ride insert(int driverId, OffsetDateTime start, OffsetDateTime end) throws SQLException {
        ValidationUtil.requirePositive(driverId, "ID водителя");
        ValidationUtil.validateRideTimes(start, end);
        String sql = "INSERT INTO carpooling.rides(driver_id,start_time,end_time) VALUES(?,?,?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            s.setInt(1, driverId);
            s.setObject(2, start);
            s.setObject(3, end);
            s.executeUpdate();
            try (ResultSet keys = s.getGeneratedKeys()) {
                if (keys.next()) return new Ride(keys.getInt(1), driverId, start, end);
            }
        }
        throw new SQLException("Не получен ID поездки");
    }

    public boolean update(Ride ride) throws SQLException {
        ValidationUtil.requirePositive(ride.id(), "ID поездки");
        ValidationUtil.requirePositive(ride.driverId(), "ID водителя");
        ValidationUtil.validateRideTimes(ride.startTime(), ride.endTime());

        try (Connection c = ConnectionManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                if (!rideExists(c, ride.id())) {
                    c.rollback();
                    return false;
                }

                short driverSeats = requireDriverSeats(c, ride.driverId());
                long activeBookings = activeBookingsCount(c, ride.id());
                if (activeBookings > driverSeats) {
                    throw new IllegalArgumentException(
                            "У нового водителя недостаточно мест. Активных броней: " + activeBookings);
                }

                List<RidePoint> points = findRidePoints(c, ride.id());
                validateAndUpdatePointTimes(c, points, ride.startTime(), ride.endTime());

                String sql = "UPDATE carpooling.rides SET driver_id=?,start_time=?,end_time=? WHERE id=?";
                try (PreparedStatement s = c.prepareStatement(sql)) {
                    s.setInt(1, ride.driverId());
                    s.setObject(2, ride.startTime());
                    s.setObject(3, ride.endTime());
                    s.setInt(4, ride.id());
                    s.executeUpdate();
                }

                c.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.rides WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }

    private static boolean rideExists(Connection c, int rideId) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT 1 FROM carpooling.rides WHERE id=?")) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static short requireDriverSeats(Connection c, int driverId) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT seats FROM carpooling.drivers WHERE id=?")) {
            s.setInt(1, driverId);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Водитель не найден: " + driverId);
                return rs.getShort("seats");
            }
        }
    }

    private static long activeBookingsCount(Connection c, int rideId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM carpooling.bookings WHERE ride_id=? AND is_active=true";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static List<RidePoint> findRidePoints(Connection c, int rideId) throws SQLException {
        List<RidePoint> points = new ArrayList<>();
        String sql = "SELECT id,title,arrival_time FROM carpooling.points " +
                "WHERE ride_id=? ORDER BY priority";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) {
                    points.add(new RidePoint(
                            rs.getInt("id"),
                            rs.getString("title"),
                            rs.getObject("arrival_time", OffsetDateTime.class)));
                }
            }
        }
        return points;
    }

    private static void validateAndUpdatePointTimes(Connection c, List<RidePoint> points,
                                                     OffsetDateTime start,
                                                     OffsetDateTime end) throws SQLException {
        if (points.size() == 1) {
            RidePoint point = points.get(0);
            if (point.arrivalTime().isBefore(start) || point.arrivalTime().isAfter(end)) {
                throw new IllegalArgumentException(
                        "Точка '" + point.title() + "' не входит в новый интервал поездки");
            }
            return;
        }

        if (points.size() < 2) return;

        for (int index = 1; index < points.size() - 1; index++) {
            RidePoint point = points.get(index);
            if (!point.arrivalTime().isAfter(start) || !point.arrivalTime().isBefore(end)) {
                throw new IllegalArgumentException(
                        "Промежуточная точка '" + point.title()
                                + "' не входит в новый интервал поездки");
            }
        }

        updatePointTime(c, points.get(0).id(), start);
        updatePointTime(c, points.get(points.size() - 1).id(), end);
    }

    private static void updatePointTime(Connection c, int pointId,
                                        OffsetDateTime arrivalTime) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "UPDATE carpooling.points SET arrival_time=? WHERE id=?")) {
            s.setObject(1, arrivalTime);
            s.setInt(2, pointId);
            s.executeUpdate();
        }
    }

    private static Ride map(ResultSet rs) throws SQLException {
        return new Ride(rs.getInt("id"), rs.getInt("driver_id"),
                rs.getObject("start_time", OffsetDateTime.class), rs.getObject("end_time", OffsetDateTime.class));
    }

    private record RidePoint(int id, String title, OffsetDateTime arrivalTime) {}
}
