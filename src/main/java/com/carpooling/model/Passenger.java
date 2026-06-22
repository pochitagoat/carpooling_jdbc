package com.carpooling.model;

public record Passenger(Integer id, String firstName, String secondName, String surname) {
    public Passenger(String firstName, String secondName, String surname) {
        this(null, firstName, secondName, surname);
    }

    public String fullName() { return firstName + " " + secondName + " " + surname; }
    public Passenger withId(int newId) { return new Passenger(newId, firstName, secondName, surname); }

    @Override
    public String toString() {
        return "Пассажир{id=%d, имя='%s'}".formatted(id, fullName());
    }
}
