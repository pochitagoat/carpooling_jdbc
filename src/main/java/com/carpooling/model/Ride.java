package com.carpooling.model;

import java.time.OffsetDateTime;

public record Ride(Integer id, int driverId, OffsetDateTime startTime, OffsetDateTime endTime) {
    public Ride(int driverId, OffsetDateTime startTime, OffsetDateTime endTime) {
        this(null, driverId, startTime, endTime);
    }

    public Ride withId(int newId) { return new Ride(newId, driverId, startTime, endTime); }
}
