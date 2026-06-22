package com.carpooling.model;

public record Feedback(Integer id, int rideId, Integer senderPassengerId, Integer senderDriverId,
                       Integer recipientPassengerId, Integer recipientDriverId, int rating) {
    public String direction() {
        return senderPassengerId != null ? "пассажир -> водитель" : "водитель -> пассажир";
    }

    public Feedback withId(int newId) {
        return new Feedback(newId, rideId, senderPassengerId, senderDriverId,
                recipientPassengerId, recipientDriverId, rating);
    }

    @Override
    public String toString() {
        return "Отзыв{id=%d, поездка=%d, направление='%s', оценка=%d}".formatted(
                id, rideId, direction(), rating);
    }
}
