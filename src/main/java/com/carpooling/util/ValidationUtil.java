package com.carpooling.util;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class ValidationUtil {
    private static final BigDecimal MIN_LATITUDE = new BigDecimal("-90");
    private static final BigDecimal MAX_LATITUDE = new BigDecimal("90");
    private static final BigDecimal MIN_LONGITUDE = new BigDecimal("-180");
    private static final BigDecimal MAX_LONGITUDE = new BigDecimal("180");

    private ValidationUtil() {}

    public static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " не должно быть пустым");
        String normalized = value.trim();
        if (normalized.length() > maxLength) throw new IllegalArgumentException(field + " должно содержать не более " + maxLength + " символов");
        return normalized;
    }

    public static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " не должно быть пустым");
        return value.trim();
    }

    public static void requirePositive(int value, String field) {
        if (value <= 0) throw new IllegalArgumentException(field + " должно быть положительным числом");
    }

    public static void requireNonNegative(int value, String field) {
        if (value < 0) throw new IllegalArgumentException(field + " не должно быть отрицательным");
    }

    public static void validateRideTimes(OffsetDateTime start, OffsetDateTime end) {
        if (start == null || end == null) throw new IllegalArgumentException("Время начала и окончания поездки обязательно");
        if (!end.isAfter(start)) throw new IllegalArgumentException("Время окончания должно быть позже времени начала поездки");
    }

    public static void validateCost(BigDecimal cost) {
        if (cost == null) throw new IllegalArgumentException("Стоимость обязательна");
        if (cost.signum() < 0) throw new IllegalArgumentException("Стоимость не должна быть отрицательной");
        BigDecimal normalized = cost.stripTrailingZeros();
        if (normalized.scale() > 2) throw new IllegalArgumentException("Стоимость должна содержать не более двух знаков после запятой");
        int integerDigits = Math.max(0, normalized.precision() - normalized.scale());
        if (integerDigits > 7) throw new IllegalArgumentException("Стоимость не должна превышать 9999999.99");
    }

    public static void validateCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) throw new IllegalArgumentException("Широта и долгота обязательны");
        if (latitude.compareTo(MIN_LATITUDE) < 0 || latitude.compareTo(MAX_LATITUDE) > 0)
            throw new IllegalArgumentException("Широта должна быть в диапазоне от -90 до 90");
        if (longitude.compareTo(MIN_LONGITUDE) < 0 || longitude.compareTo(MAX_LONGITUDE) > 0)
            throw new IllegalArgumentException("Долгота должна быть в диапазоне от -180 до 180");
        if (latitude.scale() > 6 || longitude.scale() > 6)
            throw new IllegalArgumentException("Координаты должны содержать не более шести знаков после запятой");
    }

    public static void validateRating(int rating) {
        if (rating < 1 || rating > 5) throw new IllegalArgumentException("Оценка должна быть от 1 до 5");
    }
}
