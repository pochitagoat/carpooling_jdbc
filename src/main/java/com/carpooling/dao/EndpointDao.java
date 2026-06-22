package com.carpooling.dao;

import com.carpooling.db.ConnectionManager;
import com.carpooling.model.Endpoint;
import com.carpooling.util.ValidationUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EndpointDao {
    public List<Endpoint> findAll() throws SQLException {
        List<Endpoint> result = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT ride_id,start_point_id,end_point_id FROM carpooling.endpoints ORDER BY ride_id")) {
            while (rs.next()) result.add(map(rs));
        }
        return result;
    }

    public Optional<Endpoint> findById(int rideId) throws SQLException {
        try (Connection c = ConnectionManager.getConnection(); PreparedStatement s = c.prepareStatement("SELECT ride_id,start_point_id,end_point_id FROM carpooling.endpoints WHERE ride_id=?")) {
            s.setInt(1, rideId); try (ResultSet rs = s.executeQuery()) { return rs.next() ? Optional.of(map(rs)) : Optional.empty(); }
        }
    }

    public Endpoint upsert(int rideId) throws SQLException {
        ValidationUtil.requirePositive(rideId, "ID поездки");
        try (Connection connection = ConnectionManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT 1 FROM carpooling.rides WHERE id=?")) {
                    statement.setInt(1, rideId);
                    try (ResultSet rs = statement.executeQuery()) {
                        if (!rs.next()) throw new IllegalArgumentException(
                                "Поездка не найдена: " + rideId);
                    }
                }

                List<Integer> pointIds = new ArrayList<>();
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT id FROM carpooling.points WHERE ride_id=? ORDER BY priority")) {
                    statement.setInt(1, rideId);
                    try (ResultSet rs = statement.executeQuery()) {
                        while (rs.next()) pointIds.add(rs.getInt(1));
                    }
                }
                if (pointIds.size() < 2) {
                    throw new IllegalStateException(
                            "Для endpoints у поездки должно быть не менее двух точек маршрута");
                }

                int startPointId = pointIds.get(0);
                int endPointId = pointIds.get(pointIds.size() - 1);
                boolean endpointExists;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT 1 FROM carpooling.endpoints WHERE ride_id=?")) {
                    statement.setInt(1, rideId);
                    try (ResultSet rs = statement.executeQuery()) {
                        endpointExists = rs.next();
                    }
                }

                String sql = endpointExists
                        ? "UPDATE carpooling.endpoints SET start_point_id=?,end_point_id=? WHERE ride_id=?"
                        : "INSERT INTO carpooling.endpoints(start_point_id,end_point_id,ride_id) VALUES(?,?,?)";
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setInt(1, startPointId);
                    statement.setInt(2, endPointId);
                    statement.setInt(3, rideId);
                    statement.executeUpdate();
                }
                connection.commit();
                return new Endpoint(rideId, startPointId, endPointId);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public boolean delete(int rideId) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM carpooling.endpoints WHERE ride_id=?")) {
            s.setInt(1, rideId);
            return s.executeUpdate() > 0;
        }
    }

    private static Endpoint map(ResultSet rs) throws SQLException { return new Endpoint(rs.getInt(1), rs.getInt(2), rs.getInt(3)); }
}
