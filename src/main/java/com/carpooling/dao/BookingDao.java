package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Booking;
import com.carpooling.util.ValidationUtil;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class BookingDao {
    private static final String SELECT =
            "SELECT id,passenger_id,ride_id,start_point_id,end_point_id,cost,is_active " +
                    "FROM carpooling.bookings";

    public List<Booking> findAll() throws SQLException {
        List<Booking> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(SELECT + " ORDER BY id")) { while (rs.next()) result.add(map(rs)); }
        return result;
    }

    public Optional<Booking> findById(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Booking bookSeat(int passengerId, int rideId, BigDecimal cost) throws SQLException {
        return bookSeat(passengerId, rideId, null, null, cost);
    }

    public Booking bookSeat(int passengerId, int rideId, Integer startPointId,
                            Integer endPointId, BigDecimal cost) throws SQLException {
        ValidationUtil.requirePositive(passengerId, "ID пассажира");
        ValidationUtil.requirePositive(rideId, "ID поездки");
        validateSegmentIds(startPointId, endPointId);
        ValidationUtil.validateCost(cost);

        try (Connection c = ConnectionManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                requireExists(c, "passengers", passengerId, "Пассажир");
                int seats = lockRide(c, rideId);

                PointReference startPoint = null;
                PointReference endPoint = null;
                if (startPointId != null) {
                    startPoint = findPoint(c, startPointId);
                    endPoint = findPoint(c, endPointId);
                    validateSegmentPoints(
                            rideId, startPoint, endPoint, startPointId, endPointId);
                }

                ensureNoActiveDuplicate(c, passengerId, rideId, null);
                ensureAvailableSeat(c, rideId, seats);
                Booking booking = insert(c, new Booking(
                        passengerId, rideId, startPointId, endPointId, cost, true));
                c.commit();
                return booking;
            } catch (SQLException | RuntimeException e) {
                c.rollback(); throw e;
            }
        }
    }

    public Booking createPassengerAndBooking(String firstName, String secondName, String surname,
                                             int rideId, BigDecimal cost) throws SQLException {
        firstName = ValidationUtil.requireText(firstName, "Имя", 64);
        secondName = ValidationUtil.requireText(secondName, "Отчество", 64);
        surname = ValidationUtil.requireText(surname, "Фамилия", 64);
        ValidationUtil.requirePositive(rideId, "ID поездки"); ValidationUtil.validateCost(cost);
        try (Connection c = ConnectionManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                int passengerId;
                try (PreparedStatement s = c.prepareStatement("INSERT INTO carpooling.passengers(first_name,second_name,surname) VALUES(?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    s.setString(1, firstName); s.setString(2, secondName); s.setString(3, surname); s.executeUpdate();
                    try (ResultSet keys = s.getGeneratedKeys()) { if (!keys.next()) throw new SQLException("Не получен ID пассажира"); passengerId = keys.getInt(1); }
                }
                int seats = lockRide(c, rideId);
                ensureAvailableSeat(c, rideId, seats);
                Booking booking = insert(c, new Booking(passengerId, rideId, cost, true));
                c.commit(); return booking;
            } catch (SQLException | RuntimeException e) {
                c.rollback(); throw e;
            }
        }
    }

    public Booking update(int bookingId, BigDecimal cost, boolean active) throws SQLException {
        ValidationUtil.requirePositive(bookingId, "ID бронирования"); ValidationUtil.validateCost(cost);
        try (Connection c = ConnectionManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                Booking old = findById(c, bookingId).orElseThrow(() -> new IllegalArgumentException("Бронирование не найдено: " + bookingId));
                if (active && !old.active()) {
                    int seats = lockRide(c, old.rideId());
                    ensureNoActiveDuplicate(c, old.passengerId(), old.rideId(), bookingId);
                    ensureAvailableSeat(c, old.rideId(), seats);
                }
                try (PreparedStatement s = c.prepareStatement("UPDATE carpooling.bookings SET cost=?,is_active=? WHERE id=?")) {
                    s.setBigDecimal(1, cost); s.setBoolean(2, active); s.setInt(3, bookingId); s.executeUpdate();
                }
                c.commit();
                return new Booking(bookingId, old.passengerId(), old.rideId(),
                        old.startPointId(), old.endPointId(), cost, active);
            } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
        }
    }

    public boolean cancel(int id) throws SQLException {
        ValidationUtil.requirePositive(id, "ID бронирования");
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("UPDATE carpooling.bookings SET is_active=false WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }
    public boolean delete(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.bookings WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }

    public long count() throws SQLException { return scalarLong("SELECT COUNT(*) FROM carpooling.bookings", null); }

    public Optional<Integer> findFirstRideIdAvailableForPassenger(int passengerId) throws SQLException {
        ValidationUtil.requirePositive(passengerId, "ID пассажира");
        String sql = "SELECT r.id,d.seats FROM carpooling.rides r " +
                "JOIN carpooling.drivers d ON d.id=r.driver_id ORDER BY r.id";
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rides = s.executeQuery(sql)) {
            while (rides.next()) {
                int rideId = rides.getInt("id");
                int seats = rides.getInt("seats");
                if (!hasActiveBooking(c, passengerId, rideId)
                        && activeBookingsCount(c, rideId) < seats) {
                    return Optional.of(rideId);
                }
            }
        }
        return Optional.empty();
    }

    public Optional<Integer> findFirstFullRideId() throws SQLException {
        String sql = "SELECT r.id,d.seats FROM carpooling.rides r " +
                "JOIN carpooling.drivers d ON d.id=r.driver_id ORDER BY r.id";
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rides = s.executeQuery(sql)) {
            while (rides.next()) {
                int rideId = rides.getInt("id");
                if (activeBookingsCount(c, rideId) >= rides.getInt("seats")) {
                    return Optional.of(rideId);
                }
            }
        }
        return Optional.empty();
    }

    private static int lockRide(Connection c, int rideId) throws SQLException {
        String lockSql = "SELECT d.seats FROM carpooling.rides r JOIN carpooling.drivers d ON d.id=r.driver_id WHERE r.id=? FOR UPDATE OF r";
        try (PreparedStatement s = c.prepareStatement(lockSql)) {
            s.setInt(1, rideId); try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Поездка не найдена: " + rideId);
                return rs.getInt(1);
            }
        }
    }

    private static void ensureAvailableSeat(Connection c, int rideId, int seats) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT COUNT(*) FROM carpooling.bookings WHERE ride_id=? AND is_active")) {
            s.setInt(1, rideId); try (ResultSet rs = s.executeQuery()) { rs.next(); if (rs.getLong(1) >= seats) throw new IllegalStateException("В поездке " + rideId + " нет свободных мест"); }
        }
    }

    private static void ensureNoActiveDuplicate(Connection c, int passengerId, int rideId, Integer excludedId) throws SQLException {
        String condition = "SELECT 1 FROM carpooling.bookings " +
                "WHERE passenger_id=? AND ride_id=? AND is_active=true";
        if (excludedId != null) condition += " AND id<>?";
        String sql = "SELECT EXISTS(" + condition + ")";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, passengerId); s.setInt(2, rideId);
            if (excludedId != null) s.setInt(3, excludedId);
            try (ResultSet rs = s.executeQuery()) { rs.next(); if (rs.getBoolean(1)) throw new IllegalStateException("У пассажира уже есть активная бронь на эту поездку"); }
        }
    }

    private static void validateSegmentIds(Integer startPointId, Integer endPointId) {
        if ((startPointId == null) != (endPointId == null)) {
            throw new IllegalArgumentException(
                    "Для участка маршрута необходимо указать начальную и конечную точки");
        }
        if (startPointId != null) {
            ValidationUtil.requirePositive(startPointId, "ID начальной точки");
            ValidationUtil.requirePositive(endPointId, "ID конечной точки");
            if (startPointId.equals(endPointId)) {
                throw new IllegalArgumentException(
                        "Начальная и конечная точки должны различаться");
            }
        }
    }

    private static PointReference findPoint(Connection c, int pointId) throws SQLException {
        String sql = "SELECT ride_id,priority FROM carpooling.points WHERE id=?";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, pointId);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) return null;
                return new PointReference(rs.getInt("ride_id"), rs.getShort("priority"));
            }
        }
    }

    private static void validateSegmentPoints(int rideId, PointReference startPoint,
                                              PointReference endPoint,
                                              int startPointId, int endPointId) {
        if (startPoint == null) {
            throw new IllegalArgumentException("Начальная точка не найдена: " + startPointId);
        }
        if (endPoint == null) {
            throw new IllegalArgumentException("Конечная точка не найдена: " + endPointId);
        }
        if (startPoint.rideId() != rideId || endPoint.rideId() != rideId) {
            throw new IllegalArgumentException(
                    "Начальная и конечная точки должны относиться к выбранной поездке");
        }
        if (startPoint.priority() >= endPoint.priority()) {
            throw new IllegalArgumentException(
                    "Начальная точка должна находиться раньше конечной точки маршрута");
        }
    }

    private static boolean hasActiveBooking(Connection c, int passengerId, int rideId) throws SQLException {
        String sql = "SELECT EXISTS(SELECT 1 FROM carpooling.bookings " + "WHERE passenger_id=? AND ride_id=? AND is_active=true)";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, passengerId);
            s.setInt(2, rideId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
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

    private static void requireExists(Connection c, String table, int id, String title) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT 1 FROM carpooling." + table + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { if (!rs.next()) throw new IllegalArgumentException(title + " не найден: " + id); }
        }
    }

    private static Booking insert(Connection c, Booking b) throws SQLException {
        String sql = "INSERT INTO carpooling.bookings" +
                "(passenger_id,ride_id,start_point_id,end_point_id,cost,is_active) " +
                "VALUES(?,?,?,?,?,?)";
        try (PreparedStatement s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            s.setInt(1, b.passengerId());
            s.setInt(2, b.rideId());
            setNullableInt(s, 3, b.startPointId());
            setNullableInt(s, 4, b.endPointId());
            s.setBigDecimal(5, b.cost());
            s.setBoolean(6, b.active());
            s.executeUpdate();
            try (ResultSet keys = s.getGeneratedKeys()) { if (keys.next()) return b.withId(keys.getInt(1)); }
        }
        throw new SQLException("Не получен ID бронирования");
    }

    private static Optional<Booking> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    private long scalarLong(String sql, Integer parameter) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            if (parameter != null) s.setInt(1, parameter); try (ResultSet rs = s.executeQuery()) { rs.next(); return rs.getLong(1); }
        }
    }

    private static Booking map(ResultSet rs) throws SQLException {
        return new Booking(
                rs.getInt("id"),
                rs.getInt("passenger_id"),
                rs.getInt("ride_id"),
                nullableInt(rs, "start_point_id"),
                nullableInt(rs, "end_point_id"),
                rs.getBigDecimal("cost"),
                rs.getBoolean("is_active"));
    }

    private static void setNullableInt(PreparedStatement s, int index,
                                       Integer value) throws SQLException {
        if (value == null) s.setNull(index, Types.INTEGER); else s.setInt(index, value);
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private record PointReference(int rideId, short priority) {}
}
