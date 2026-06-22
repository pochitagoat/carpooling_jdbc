package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Driver;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DriverDao {
    private static final String SELECT = "SELECT id, car_model, first_name, second_name, surname, seats FROM carpooling.drivers";

    public List<Driver> findAll() throws SQLException {
        List<Driver> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(SELECT + " ORDER BY id")) {
            while (rs.next()) result.add(map(rs));
        }
        return result;
    }

    public Optional<Driver> findById(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id);
            try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Driver insert(Driver driver) throws SQLException {
        String sql = "INSERT INTO carpooling.drivers(car_model,first_name,second_name,surname,seats) VALUES(?,?,?,?,?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(s, driver);
            s.executeUpdate();
            try (ResultSet keys = s.getGeneratedKeys()) {
                if (keys.next()) return driver.withId(keys.getInt(1));
            }
        }
        throw new SQLException("Не получен ID водителя");
    }

    public boolean update(Driver driver) throws SQLException {
        String sql = "UPDATE carpooling.drivers SET car_model=?,first_name=?,second_name=?,surname=?,seats=? WHERE id=?";
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            bind(s, driver);
            s.setInt(6, driver.id());
            return s.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.drivers WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }

    public long count() throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM carpooling.drivers")) { rs.next(); return rs.getLong(1); }
    }

    public long maxActiveBookings(int driverId) throws SQLException {
        long maximum = 0;
        String ridesSql = "SELECT id FROM carpooling.rides WHERE driver_id=?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ridesStatement = c.prepareStatement(ridesSql)) {
            ridesStatement.setInt(1, driverId);
            try (ResultSet rides = ridesStatement.executeQuery()) {
                while (rides.next()) {
                    String bookingsSql = "SELECT COUNT(*) FROM carpooling.bookings WHERE ride_id=? AND is_active=true";
                    try (PreparedStatement bookingsStatement = c.prepareStatement(bookingsSql)) {
                        bookingsStatement.setInt(1, rides.getInt("id"));
                        try (ResultSet bookings = bookingsStatement.executeQuery()) {
                            bookings.next();
                            maximum = Math.max(maximum, bookings.getLong(1));
                        }
                    }
                }
            }
        }
        return maximum;
    }

    private static void bind(PreparedStatement s, Driver d) throws SQLException {
        s.setString(1, d.carModel()); s.setString(2, d.firstName()); s.setString(3, d.secondName());
        s.setString(4, d.surname()); s.setShort(5, d.seats());
    }

    private static Driver map(ResultSet rs) throws SQLException {
        return new Driver(rs.getInt("id"), rs.getString("car_model"), rs.getString("first_name"),
                rs.getString("second_name"), rs.getString("surname"), rs.getShort("seats"));
    }
}
