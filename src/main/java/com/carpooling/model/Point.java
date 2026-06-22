package com.carpooling.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record Point(Integer id, int rideId, OffsetDateTime arrivalTime, String title,
                    BigDecimal latitude, BigDecimal longitude, short priority) {
    public Point(int rideId, OffsetDateTime arrivalTime, String title, BigDecimal latitude,
                 BigDecimal longitude, short priority) {
        this(null, rideId, arrivalTime, title, latitude, longitude, priority);
    }

    public Point withId(int newId) { return new Point(newId, rideId, arrivalTime, title, latitude, longitude, priority); }

    @Override
    public String toString() {
        return "Точка{id=%d, название='%s', прибытие=%s, порядок=%d}".formatted(
                id, title, arrivalTime, priority);
    }
}
