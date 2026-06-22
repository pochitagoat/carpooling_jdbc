package com.carpooling.service;

import com.carpooling.db.ConnectionManager;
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

public class BusinessQueryService {
    public void findSuitableRides(String fromCity, String toCity,
                                  OffsetDateTime earliestStart) throws SQLException {
        fromCity = ValidationUtil.requireText(fromCity, "Город отправления");
        toCity = ValidationUtil.requireText(toCity, "Город прибытия");
        if (earliestStart == null) {
            throw new IllegalArgumentException("Минимальное время отправления обязательно");
        }

        header("Подходящие поездки: " + fromCity + " -> " + toCity);
        String sql = """
                SELECT r.id,r.driver_id,r.start_time,d.first_name,d.second_name,
                       d.surname,d.car_model,d.seats
                FROM carpooling.rides r
                JOIN carpooling.drivers d ON d.id=r.driver_id
                WHERE r.start_time>=?
                ORDER BY r.start_time
                """;

        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setObject(1, earliestStart);
            List<RideCandidate> rides = new ArrayList<>();
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) {
                    rides.add(new RideCandidate(
                            rs.getInt("id"),
                            rs.getInt("driver_id"),
                            rs.getString("first_name") + " " + rs.getString("second_name") + " "
                                    + rs.getString("surname"),
                            rs.getString("car_model"),
                            rs.getObject("start_time", OffsetDateTime.class),
                            rs.getInt("seats")));
                }
            }

            System.out.printf("%-4s %-28s %-18s %-25s %-9s %-10s%n",
                    "ID", "Водитель", "Автомобиль", "Отправление", "Рейтинг", "Свободно");
            for (RideCandidate ride : rides) {
                long activeBookings = activeBookings(c, ride.rideId());
                if (activeBookings < ride.seats()
                        && routeContainsSegment(c, ride.rideId(), fromCity, toCity)) {
                    System.out.printf("%-4d %-28s %-18s %-25s %-9s %-10d%n",
                            ride.rideId(), ride.driverName(), ride.carModel(), ride.startTime(),
                            rating(driverRating(c, ride.driverId())),
                            ride.seats() - activeBookings);
                }
            }
        }
    }

    public void rideStatistics(int rideId) throws SQLException {
        ValidationUtil.requirePositive(rideId, "ID поездки");
        header("Подробная статистика поездки " + rideId);

        String sql = """
                SELECT d.first_name,d.second_name,d.surname,d.car_model,
                       r.start_time,r.end_time,d.seats
                FROM carpooling.rides r
                JOIN carpooling.drivers d ON d.id=r.driver_id
                WHERE r.id=?
                """;
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Поездка не найдена: " + rideId);

                long active = activeBookings(c, rideId);
                System.out.println("Маршрут: " + routeTitle(c, rideId));
                System.out.println("Водитель: " + rs.getString("first_name") + " "
                        + rs.getString("second_name") + " " + rs.getString("surname"));
                System.out.println("Автомобиль: " + rs.getString("car_model"));
                System.out.println("Отправление: " + rs.getObject("start_time"));
                System.out.println("Окончание: " + rs.getObject("end_time"));
                System.out.println("Всего мест: " + rs.getInt("seats"));
                System.out.println("Активных броней: " + active);
                System.out.println("Свободных мест: " + (rs.getInt("seats") - active));
                System.out.println("Выручка: " + activeBookingRevenue(c, rideId));
            }
        }
    }

    public void availableSeatsForRide(int rideId) throws SQLException {
        ValidationUtil.requirePositive(rideId, "ID поездки");
        header("Свободные места в поездке " + rideId);

        String sql = "SELECT d.seats FROM carpooling.rides r "
                + "JOIN carpooling.drivers d ON d.id=r.driver_id WHERE r.id=?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Поездка не найдена: " + rideId);
                int seats = rs.getInt("seats");
                long active = activeBookings(c, rideId);
                System.out.printf(
                        "Поездка: %d%nМест у водителя: %d%nАктивных броней: %d%nСвободных мест: %d%n",
                        rideId, seats, active, seats - active);
            }
        }
    }

    public void participantRatings() throws SQLException {
        header("Рейтинг участников системы");
        List<ParticipantRating> rows = new ArrayList<>();

        try (Connection c = ConnectionManager.getConnection()) {
            loadParticipantRatings(c, "Водитель", "drivers", "recipient_driver_id", rows);
            loadParticipantRatings(c, "Пассажир", "passengers", "recipient_passenger_id", rows);
        }

        rows.sort((left, right) -> Double.compare(
                ratingValue(right.rating()), ratingValue(left.rating())));
        System.out.printf("%-10s %-4s %-22s %-8s %-8s%n",
                "Роль", "ID", "Участник", "Отзывы", "Рейтинг");
        for (ParticipantRating row : rows) {
            System.out.printf("%-10s %-4d %-22s %-8d %-8s%n",
                    row.role(), row.id(), row.participant(), row.reviews(), rating(row.rating()));
        }
    }

    public void rideRevenue() throws SQLException {
        header("Выручка по поездкам");
        String sql = """
                SELECT r.id,d.first_name,d.surname,COUNT(b.id),SUM(b.cost)
                FROM carpooling.bookings b
                JOIN carpooling.rides r ON r.id=b.ride_id
                JOIN carpooling.drivers d ON d.id=r.driver_id
                WHERE b.is_active=true
                GROUP BY r.id,d.id
                ORDER BY SUM(b.cost) DESC
                """;
        try (Connection c = ConnectionManager.getConnection();
             Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            System.out.printf("%-7s %-22s %-10s %-12s%n",
                    "Поездка", "Водитель", "Брони", "Выручка");
            while (rs.next()) {
                System.out.printf("%-7d %-22s %-10d %-12s%n",
                        rs.getInt(1), rs.getString(2) + " " + rs.getString(3),
                        rs.getLong(4), rs.getBigDecimal(5));
            }
        }
    }

    public void runAll() throws SQLException {
        findSuitableRides("Тверь", "Санкт-Петербург",
                OffsetDateTime.parse("2026-04-01T00:00:00+03:00"));
        rideStatistics(2);
        availableSeatsForRide(1);
        participantRatings();
        rideRevenue();
    }

    private static boolean routeContainsSegment(Connection c, int rideId,
                                                String fromCity, String toCity) throws SQLException {
        String sql = "SELECT title FROM carpooling.points WHERE ride_id=? ORDER BY priority";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            boolean departureFound = false;
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) {
                    String title = rs.getString("title");
                    if (departureFound && title.equalsIgnoreCase(toCity)) return true;
                    if (title.equalsIgnoreCase(fromCity)) departureFound = true;
                }
            }
        }
        return false;
    }

    private static long activeBookings(Connection c, int rideId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM carpooling.bookings WHERE ride_id=? AND is_active=true";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static BigDecimal driverRating(Connection c, int driverId) throws SQLException {
        String sql = "SELECT AVG(rating) FROM carpooling.feedbacks WHERE recipient_driver_id=?";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, driverId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private static BigDecimal activeBookingRevenue(Connection c, int rideId) throws SQLException {
        String sql = "SELECT SUM(cost) FROM carpooling.bookings WHERE ride_id=? AND is_active=true";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                rs.next();
                BigDecimal revenue = rs.getBigDecimal(1);
                return revenue != null ? revenue : BigDecimal.ZERO;
            }
        }
    }

    private static String routeTitle(Connection c, int rideId) throws SQLException {
        List<String> titles = new ArrayList<>();
        String sql = "SELECT title FROM carpooling.points WHERE ride_id=? ORDER BY priority";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, rideId);
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) titles.add(rs.getString("title"));
            }
        }
        return titles.isEmpty() ? "маршрут не задан" : String.join(" -> ", titles);
    }

    private static void loadParticipantRatings(Connection c, String role, String table,
                                               String recipientColumn,
                                               List<ParticipantRating> result) throws SQLException {
        String participantsSql = "SELECT id,first_name,surname FROM carpooling." + table + " ORDER BY id";
        List<Participant> participants = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(participantsSql)) {
            while (rs.next()) {
                participants.add(new Participant(
                        rs.getInt("id"), rs.getString("first_name") + " " + rs.getString("surname")));
            }
        }

        String feedbackSql = "SELECT COUNT(*),AVG(rating) FROM carpooling.feedbacks WHERE "
                + recipientColumn + "=?";
        for (Participant participant : participants) {
            try (PreparedStatement s = c.prepareStatement(feedbackSql)) {
                s.setInt(1, participant.id());
                try (ResultSet rs = s.executeQuery()) {
                    rs.next();
                    result.add(new ParticipantRating(
                            role, participant.id(), participant.name(),
                            rs.getLong(1), rs.getBigDecimal(2)));
                }
            }
        }
    }

    private static String rating(BigDecimal value) {
        return value == null ? "-" : "%.2f".formatted(value);
    }

    private static double ratingValue(BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }

    private static void header(String title) {
        System.out.println("\n== " + title + " ==");
    }

    private record RideCandidate(int rideId, int driverId, String driverName,
                                 String carModel, OffsetDateTime startTime, int seats) {}

    private record Participant(int id, String name) {}

    private record ParticipantRating(String role, int id, String participant,
                                     long reviews, BigDecimal rating) {}
}
