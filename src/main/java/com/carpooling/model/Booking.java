package com.carpooling.model;

import java.math.BigDecimal;

public record Booking(Integer id, int passengerId, int rideId,
                      Integer startPointId, Integer endPointId,
                      BigDecimal cost, boolean active) {
    public Booking(int passengerId, int rideId, BigDecimal cost, boolean active) {
        this(null, passengerId, rideId, null, null, cost, active);
    }

    public Booking(int passengerId, int rideId, Integer startPointId, Integer endPointId,
                   BigDecimal cost, boolean active) {
        this(null, passengerId, rideId, startPointId, endPointId, cost, active);
    }

    public Booking withId(int newId) {
        return new Booking(newId, passengerId, rideId, startPointId, endPointId, cost, active);
    }
}
