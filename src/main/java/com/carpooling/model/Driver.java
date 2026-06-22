package com.carpooling.model;

public record Driver(Integer id, String carModel, String firstName, String secondName, String surname, short seats) {
    public Driver(String carModel, String firstName, String secondName, String surname, short seats) {
        this(null, carModel, firstName, secondName, surname, seats);
    }

    public String fullName() { return firstName + " " + secondName + " " + surname; }
    public Driver withId(int newId) { return new Driver(newId, carModel, firstName, secondName, surname, seats); }

    @Override
    public String toString() {
        return "Водитель{id=%d, имя='%s', автомобиль='%s', места=%d}".formatted(
                id, fullName(), carModel, seats);
    }
}
