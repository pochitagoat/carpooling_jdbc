CREATE SCHEMA IF NOT EXISTS carpooling;

DROP TABLE IF EXISTS carpooling.endpoints CASCADE;
DROP TABLE IF EXISTS carpooling.feedbacks CASCADE;
DROP TABLE IF EXISTS carpooling.bookings CASCADE;
DROP TABLE IF EXISTS carpooling.points CASCADE;
DROP TABLE IF EXISTS carpooling.rides CASCADE;
DROP TABLE IF EXISTS carpooling.passengers CASCADE;
DROP TABLE IF EXISTS carpooling.drivers CASCADE;

CREATE TABLE carpooling.drivers (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    car_model VARCHAR(64) NOT NULL,
    first_name VARCHAR(64) NOT NULL,
    second_name VARCHAR(64) NOT NULL,
    surname VARCHAR(64) NOT NULL,
    seats SMALLINT NOT NULL CONSTRAINT chk_driver_seats CHECK (seats > 0)
);

CREATE TABLE carpooling.passengers (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_name VARCHAR(64) NOT NULL,
    second_name VARCHAR(64) NOT NULL,
    surname VARCHAR(64) NOT NULL
);

CREATE TABLE carpooling.rides (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    driver_id INT NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_rides_driver_id
        FOREIGN KEY (driver_id) REFERENCES carpooling.drivers(id) ON DELETE CASCADE,
    CONSTRAINT chk_rides_time CHECK (end_time > start_time)
);

CREATE TABLE carpooling.feedbacks (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ride_id INT NOT NULL,
    sender_passenger_id INT,
    sender_driver_id INT,
    recipient_passenger_id INT,
    recipient_driver_id INT,
    rating INT NOT NULL CONSTRAINT chk_feedback_rating CHECK (rating >= 1 AND rating <= 5),
    CONSTRAINT fk_feedback_ride_id FOREIGN KEY (ride_id) REFERENCES carpooling.rides(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_sender_passenger_id FOREIGN KEY (sender_passenger_id) REFERENCES carpooling.passengers(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_sender_driver_id FOREIGN KEY (sender_driver_id) REFERENCES carpooling.drivers(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_recipient_passenger_id FOREIGN KEY (recipient_passenger_id) REFERENCES carpooling.passengers(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_recipient_driver_id FOREIGN KEY (recipient_driver_id) REFERENCES carpooling.drivers(id) ON DELETE CASCADE,
    CONSTRAINT chk_feedback_sender CHECK (
        (sender_passenger_id IS NOT NULL AND sender_driver_id IS NULL) OR
        (sender_passenger_id IS NULL AND sender_driver_id IS NOT NULL)
    ),
    CONSTRAINT chk_feedback_recipient CHECK (
        (recipient_passenger_id IS NOT NULL AND recipient_driver_id IS NULL) OR
        (recipient_passenger_id IS NULL AND recipient_driver_id IS NOT NULL)
    )
);

CREATE TABLE carpooling.points (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ride_id INT NOT NULL,
    arrival_time TIMESTAMPTZ NOT NULL,
    title TEXT NOT NULL,
    latitude NUMERIC(9, 6) NOT NULL,
    longitude NUMERIC(9, 6) NOT NULL,
    priority SMALLINT NOT NULL,
    CONSTRAINT fk_point_ride_id FOREIGN KEY (ride_id) REFERENCES carpooling.rides(id) ON DELETE CASCADE
);

CREATE TABLE carpooling.bookings (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    passenger_id INT NOT NULL,
    ride_id INT NOT NULL,
    start_point_id INT,
    end_point_id INT,
    cost NUMERIC(9, 2) NOT NULL CONSTRAINT chk_booking_cost CHECK (cost >= 0),
    is_active BOOLEAN NOT NULL,
    CONSTRAINT fk_booking_passenger_id FOREIGN KEY (passenger_id) REFERENCES carpooling.passengers(id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_ride_id FOREIGN KEY (ride_id) REFERENCES carpooling.rides(id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_start_point_id FOREIGN KEY (start_point_id) REFERENCES carpooling.points(id),
    CONSTRAINT fk_booking_end_point_id FOREIGN KEY (end_point_id) REFERENCES carpooling.points(id),
    CONSTRAINT chk_booking_segment CHECK (
        (start_point_id IS NULL AND end_point_id IS NULL) OR
        (start_point_id IS NOT NULL AND end_point_id IS NOT NULL AND start_point_id <> end_point_id)
    )
);

CREATE TABLE carpooling.endpoints (
    ride_id INT PRIMARY KEY,
    start_point_id INT NOT NULL,
    end_point_id INT NOT NULL,
    CONSTRAINT fk_endpoints_ride_id FOREIGN KEY (ride_id) REFERENCES carpooling.rides(id) ON DELETE CASCADE,
    CONSTRAINT fk_endpoints_start_point_id FOREIGN KEY (start_point_id) REFERENCES carpooling.points(id) ON DELETE CASCADE,
    CONSTRAINT fk_endpoints_end_point_id FOREIGN KEY (end_point_id) REFERENCES carpooling.points(id) ON DELETE CASCADE,
    CONSTRAINT chk_endpoints_difference CHECK (start_point_id <> end_point_id)
);
