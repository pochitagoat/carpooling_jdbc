package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Passenger;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PassengerDao {
    private static final String SELECT = "SELECT id, first_name, second_name, surname FROM carpooling.passengers";

    public List<Passenger> findAll() throws SQLException {
        List<Passenger> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(SELECT + " ORDER BY id")) { while (rs.next()) result.add(map(rs)); }
        return result;
    }

    public Optional<Passenger> findById(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(SELECT + " WHERE id=?")) {
            s.setInt(1, id); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Passenger insert(Passenger passenger) throws SQLException {
        String sql = "INSERT INTO carpooling.passengers(first_name,second_name,surname) VALUES(?,?,?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(s, passenger);
            s.executeUpdate();
            try (ResultSet keys = s.getGeneratedKeys()) {
                if (keys.next()) return passenger.withId(keys.getInt(1));
            }
        }
        throw new SQLException("Не получен ID пассажира");
    }

    public boolean update(Passenger passenger) throws SQLException {
        String sql = "UPDATE carpooling.passengers SET first_name=?,second_name=?,surname=? WHERE id=?";
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            bind(s, passenger);
            s.setInt(4, passenger.id());
            return s.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.passengers WHERE id=?")) {
            s.setInt(1, id);
            return s.executeUpdate() > 0;
        }
    }

    public long count() throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM carpooling.passengers")) { rs.next(); return rs.getLong(1); }
    }

    private static void bind(PreparedStatement s, Passenger p) throws SQLException {
        s.setString(1, p.firstName()); s.setString(2, p.secondName()); s.setString(3, p.surname());
    }

    private static Passenger map(ResultSet rs) throws SQLException {
        return new Passenger(rs.getInt("id"), rs.getString("first_name"), rs.getString("second_name"), rs.getString("surname"));
    }
}
