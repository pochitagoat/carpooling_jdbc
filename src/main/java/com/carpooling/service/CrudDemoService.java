package com.carpooling.service;

import com.carpooling.dao.*;
import com.carpooling.db.ConnectionManager;
import com.carpooling.model.*;
import com.carpooling.util.ValidationUtil;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

public class CrudDemoService {
    private final DriverDao drivers = new DriverDao();
    private final PassengerDao passengers = new PassengerDao();
    private final RideDao rides = new RideDao();
    private final PointDao points = new PointDao();
    private final EndpointDao endpoints = new EndpointDao();
    private final BookingDao bookings = new BookingDao();
    private final FeedbackDao feedbacks = new FeedbackDao();

    public void listDrivers() throws SQLException {
        System.out.printf("%-4s %-28s %-18s %-5s%n", "ID", "Водитель", "Автомобиль", "Места");
        for (Driver d : drivers.findAll()) System.out.printf("%-4d %-28s %-18s %-5d%n",d.id(),d.fullName(),d.carModel(),d.seats());
    }

    public void createDriver(String car, String first, String second, String surname, short seats) throws SQLException {
        validateDriver(car,first,second,surname,seats);
        System.out.println("Созданный водитель: " + drivers.insert(new Driver(car.trim(),first.trim(),second.trim(),surname.trim(),seats)));
    }

    public void updateDriver(int id, String car, String first, String second, String surname, short seats) throws SQLException {
        validateDriver(car,first,second,surname,seats); ValidationUtil.requirePositive(id,"ID водителя");
        long occupiedSeats = drivers.maxActiveBookings(id);
        if (seats < occupiedSeats) throw new IllegalArgumentException("Количество мест нельзя уменьшить ниже числа активных броней: " + occupiedSeats);
        Driver driver = new Driver(id,car.trim(),first.trim(),second.trim(),surname.trim(),seats);
        if (!drivers.update(driver)) throw new IllegalArgumentException("Водитель не найден: " + id);
        System.out.println("Обновленный водитель: " + driver);
    }

    public void deleteDriver(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID водителя"); result(drivers.delete(id),"Водитель удален","Водитель не найден"); }

    public void listPassengers() throws SQLException {
        System.out.printf("%-4s %-28s%n","ID","Пассажир"); for (Passenger p:passengers.findAll()) System.out.printf("%-4d %-28s%n",p.id(),p.fullName());
    }

    public Passenger createPassenger(String first,String second,String surname) throws SQLException {
        Passenger p = passengers.insert(new Passenger(text(first,"Имя",64),text(second,"Отчество",64),text(surname,"Фамилия",64)));
        System.out.println("Созданный пассажир: " + p); return p;
    }

    public void updatePassenger(int id,String first,String second,String surname) throws SQLException {
        ValidationUtil.requirePositive(id,"ID пассажира");
        Passenger p = new Passenger(id,text(first,"Имя",64),text(second,"Отчество",64),text(surname,"Фамилия",64));
        if (!passengers.update(p)) throw new IllegalArgumentException("Пассажир не найден: " + id);
        System.out.println("Обновленный пассажир: " + p);
    }

    public void deletePassenger(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID пассажира"); result(passengers.delete(id),"Пассажир удален","Пассажир не найден"); }

    public void listRides() throws SQLException {
        System.out.printf("%-4s %-28s %-20s %-20s %-35s%n",
                "ID", "Водитель", "Начало", "Окончание", "Маршрут");
        for (Ride ride : rides.findAll()) {
            Driver driver = drivers.findById(ride.driverId()).orElse(null);
            List<Point> routePoints = points.findByRideId(ride.id());
            String route = routePoints.isEmpty()
                    ? "нет точек"
                    : routePoints.stream().map(Point::title).collect(Collectors.joining(" -> "));
            System.out.printf("%-4d %-28s %-20s %-20s %-35s%n",
                    ride.id(),
                    driver != null ? driver.fullName() : "нет",
                    ride.startTime(),
                    ride.endTime(),
                    route);
        }
    }

    public void createRide(int driverId, OffsetDateTime start, OffsetDateTime end) throws SQLException {
        ValidationUtil.requirePositive(driverId,"ID водителя");
        ValidationUtil.validateRideTimes(start,end);
        if (drivers.findById(driverId).isEmpty()) throw new IllegalArgumentException("Водитель не найден: " + driverId);
        Ride ride = rides.insert(driverId,start,end);
        System.out.println("Созданная поездка: " + rideText(ride));
    }

    public void updateRide(int id,int driverId,OffsetDateTime start,OffsetDateTime end) throws SQLException {
        ValidationUtil.requirePositive(id,"ID поездки");
        ValidationUtil.requirePositive(driverId,"ID водителя");
        ValidationUtil.validateRideTimes(start,end);
        Ride ride = new Ride(id,driverId,start,end);
        if (!rides.update(ride)) throw new IllegalArgumentException("Поездка не найдена: " + id);
        System.out.println("Обновленная поездка: " + rideText(ride));
    }

    public void deleteRide(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID поездки"); result(rides.delete(id),"Поездка удалена","Поездка не найдена"); }

    public void listPoints() throws SQLException {
        System.out.printf("%-4s %-7s %-24s %-25s %-10s %-10s %-8s%n","ID","Поездка","Город","Прибытие","Широта","Долгота","Порядок");
        for (Point p:points.findAll()) System.out.printf("%-4d %-7d %-24s %-25s %-10s %-10s %-8d%n",p.id(),p.rideId(),p.title(),p.arrivalTime(),p.latitude(),p.longitude(),p.priority());
    }

    public void addPoint(int rideId,String title,OffsetDateTime arrivalTime,BigDecimal lat,BigDecimal lon) throws SQLException {
        Point point = points.insert(rideId,title,arrivalTime,lat,lon);
        System.out.println("Созданная точка: " + point);
    }

    public void updatePoint(int id,String title,OffsetDateTime arrivalTime,BigDecimal lat,BigDecimal lon) throws SQLException {
        System.out.println("Обновленная точка: " +
                points.update(id,title,arrivalTime,lat,lon));
    }

    public void deletePoint(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID точки"); result(points.delete(id),"Точка удалена","Точка не найдена"); }

    public void listEndpoints() throws SQLException {
        System.out.printf("%-7s %-24s %-24s%n",
                "Поездка", "Начальный город", "Конечный город");
        for (Endpoint endpoint : endpoints.findAll()) {
            java.util.List<Point> routePoints = points.findByRideId(endpoint.rideId());
            if (routePoints.isEmpty()) {
                throw new IllegalStateException(
                        "У поездки " + endpoint.rideId() + " нет точек маршрута");
            }
            Point startPoint = routePoints.get(0);
            Point endPoint = routePoints.get(routePoints.size() - 1);
            System.out.printf("%-7d %-24s %-24s%n",
                    endpoint.rideId(), startPoint.title(), endPoint.title());
        }
    }

    public void setEndpoint(int rideId) throws SQLException {
        Endpoint endpoint = endpoints.upsert(rideId);
        String startTitle = points.findById(endpoint.startPointId()).map(Point::title).orElse("нет");
        String endTitle = points.findById(endpoint.endPointId()).map(Point::title).orElse("нет");
        System.out.printf("Границы маршрута установлены: Конечные точки{поездка=%d, начало=%s, окончание=%s}%n",
                rideId, startTitle, endTitle);
    }
    public void deleteEndpoint(int rideId) throws SQLException { ValidationUtil.requirePositive(rideId,"ID поездки"); result(endpoints.delete(rideId),"Конечная точка удалена","Конечная точка не найдена"); }

    public void listBookings() throws SQLException {
        System.out.printf("%-4s %-28s %-7s %-36s %-10s %-8s%n",
                "ID", "Пассажир", "Поездка", "Участок", "Стоимость", "Активна");
        for (Booking booking : bookings.findAll()) {
            Passenger passenger = passengers.findById(booking.passengerId()).orElse(null);
            System.out.printf("%-4d %-28s %-7d %-36s %-10s %-8s%n",
                    booking.id(),
                    passenger != null ? passenger.fullName() : "нет",
                    booking.rideId(),
                    segmentTitle(booking),
                    booking.cost(),
                    booking.active() ? "да" : "нет");
        }
    }

    public void createBooking(int passengerId,int rideId,BigDecimal cost) throws SQLException {
        createBooking(passengerId, rideId, null, null, cost);
    }
    public void createBooking(int passengerId, int rideId, Integer startPointId,
                              Integer endPointId, BigDecimal cost) throws SQLException {
        Booking booking = bookings.bookSeat(
                passengerId, rideId, startPointId, endPointId, cost);
        System.out.println("Созданная бронь: " + bookingText(booking));
    }
    public void updateBooking(int id,BigDecimal cost,boolean active) throws SQLException { Booking b=bookings.update(id,cost,active);System.out.printf("Обновленная бронь: id=%d, стоимость=%s, активна=%s%n",b.id(),b.cost(),b.active()?"да":"нет"); }
    public void cancelBooking(int id) throws SQLException { result(bookings.cancel(id),"Бронь отменена","Бронь не найдена"); }
    public void deleteBooking(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID бронирования"); result(bookings.delete(id),"Бронь удалена","Бронь не найдена"); }

    public void listFeedbacks() throws SQLException {
        System.out.printf("%-4s %-7s %-22s %-6s%n","ID","Поездка","Направление","Оценка");
        for (Feedback f:feedbacks.findAll()) System.out.printf("%-4d %-7d %-22s %-6d%n",f.id(),f.rideId(),f.direction(),f.rating());
    }

    public void passengerToDriverFeedback(int ride,int passenger,int driver,int rating) throws SQLException { System.out.println("Созданный отзыв: "+feedbacks.passengerToDriver(ride,passenger,driver,rating)); }
    public void driverToPassengerFeedback(int ride,int driver,int passenger,int rating) throws SQLException { System.out.println("Созданный отзыв: "+feedbacks.driverToPassenger(ride,driver,passenger,rating)); }
    public void updateFeedbackRating(int id,int rating) throws SQLException { result(feedbacks.updateRating(id,rating),"Обновленный рейтинг","Отзыв не найден"); }
    public void deleteFeedback(int id) throws SQLException { ValidationUtil.requirePositive(id,"ID отзыва"); result(feedbacks.delete(id),"Отзыв удален","Отзыв не найден"); }

    public void demoRead() throws SQLException {
        printHeader("ЧТЕНИЕ - все таблицы");
        listDrivers();
        System.out.println();
        listPassengers();
        System.out.println();
        listRides();
        System.out.println();
        listPoints();
        System.out.println();
        listEndpoints();
        System.out.println();
        listBookings();
        System.out.println();
        listFeedbacks();
        printDivider();
    }

    public Passenger demoCreate() throws SQLException {
        printHeader("СОЗДАНИЕ - пассажир");
        Passenger passenger = passengers.insert(new Passenger("Виталий", "Цаль", "Олегович"));
        System.out.println("Созданный пассажир: " + passenger);
        System.out.println("Результат создания сохранен в базе данных");
        printDivider();
        return passenger;
    }

    public void demoUpdate(int passengerId) throws SQLException {
        printHeader("ОБНОВЛЕНИЕ - имя созданного пассажира");
        Passenger passenger = passengers.findById(passengerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Демонстрационный пассажир не найден: " + passengerId));
        System.out.println("Пассажир до обновления: " + passenger);
        Passenger updated = new Passenger(passenger.id(), passenger.firstName(), passenger.secondName(),
                passenger.surname() + "-Обновлен");
        passengers.update(updated);
        System.out.println("Пассажир после обновления: " + updated);
        System.out.println("Результат обновления сохранен в базе данных");
        printDivider();
    }

    public void demoDelete() throws SQLException {
        printHeader("УДАЛЕНИЕ - временный водитель");
        Driver driver = drivers.insert(new Driver(
                "Демо-авто", "Временный", "Тестовый", "Водитель", (short) 1));
        System.out.println("Создан временный водитель, id=" + driver.id());
        boolean deleted = drivers.delete(driver.id());
        boolean absentAfterDelete = drivers.findById(driver.id()).isEmpty();
        System.out.println(deleted ? "Временный водитель удален" : "Водитель не найден");
        System.out.println("Проверка удаления, запись отсутствует: " +
                (absentAfterDelete ? "да" : "нет"));
        printDivider();
    }

    public void demoTransactionCommit(int passengerId) throws SQLException {
        printHeader("ПОДТВЕРЖДЕНИЕ ТРАНЗАКЦИИ - бронирование");
        int rideId = findDemoRideId(passengerId);
        Booking booking = bookings.bookSeat(passengerId, rideId, new BigDecimal("1500.00"));
        System.out.println("Бронь создана в транзакции: " + bookingText(booking));
        System.out.println("Транзакция зафиксирована, бронь сохранена в базе данных");
        printDivider();
    }

    public void demoTransactionRollback() throws SQLException {
        printHeader("ОТКАТ ТРАНЗАКЦИИ - пассажир и бронирование");
        int fullRideId = bookings.findFirstFullRideId()
                .orElseThrow(() -> new IllegalStateException(
                        "Для демонстрации отката не найдена заполненная поездка"));
        long passengersBefore = passengers.count();
        long bookingsBefore = bookings.count();

        System.out.printf("Создание временного пассажира и брони на заполненную поездку=%d%n", fullRideId);
        try {
            bookings.createPassengerAndBooking(
                    "Роллбек", "Роллбеков", "Роллбекович", fullRideId,
                    new BigDecimal("1700.00"));
        } catch (IllegalStateException e) {
            boolean passengerRolledBack = passengers.count() == passengersBefore;
            boolean bookingRolledBack = bookings.count() == bookingsBefore;

            System.out.println("Не удалось создать бронь: " + e.getMessage());
            System.out.println("Транзакция отменена");
            System.out.println("Количество пассажиров не изменилось: " +
                    (passengerRolledBack ? "да" : "нет"));
            System.out.println("Количество броней не изменилось: " +
                    (bookingRolledBack ? "да" : "нет"));
            printDivider();
            return;
        }
        throw new IllegalStateException(
                "Ошибка демонстрации отката: бронь на заполненную поездку неожиданно создалась");
    }

    public void runAll() throws SQLException {
        printHeader("ДЕМОНСТРАЦИЯ CRUD");
        System.out.println("Результаты демонстрации останутся в базе данных.");
        System.out.println("Перед повторным запуском демонстрации пересоздайте базу данных.");
        Passenger passenger = demoCreate();
        demoRead();
        demoUpdate(passenger.id());
        demoDelete();
        demoTransactionCommit(passenger.id());
        demoTransactionRollback();
    }

    private static void validateDriver(String car,String first,String second,String surname,short seats) {
        text(car,"Марка и модель автомобиля",64);text(first,"Имя",64);text(second,"Отчество",64);text(surname,"Фамилия",64);ValidationUtil.requirePositive(seats,"Количество мест");
    }
    private static String text(String value,String title,int max){return ValidationUtil.requireText(value,title,max);}
    private static void result(boolean ok,String success,String failure){System.out.println(ok?success:failure);}
    public static void printHeader(String title) {
        System.out.println();
        System.out.println("== " + title + " ==");
    }

    public static void printDivider() {
        System.out.println("-".repeat(80));
    }

    private int findDemoRideId(int passengerId) throws SQLException {
        return bookings.findFirstRideIdAvailableForPassenger(passengerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Для демонстрационного пассажира нет поездок со свободными местами: " +
                                passengerId));
    }

    private String bookingText(Booking booking) throws SQLException {
        Passenger passenger = passengers.findById(booking.passengerId()).orElse(null);
        return "Бронь{id=%d, пассажир=%s, поездка=%d, участок=%s, стоимость=%s, активна=%s}".formatted(
                booking.id(),
                passenger != null ? passenger.fullName() : "нет",
                booking.rideId(),
                segmentTitle(booking),
                booking.cost(),
                booking.active() ? "да" : "нет");
    }

    private String segmentTitle(Booking booking) throws SQLException {
        if (booking.startPointId() == null || booking.endPointId() == null) {
            return "весь маршрут";
        }
        String startTitle = points.findById(booking.startPointId())
                .map(Point::title)
                .orElse("нет");
        String endTitle = points.findById(booking.endPointId())
                .map(Point::title)
                .orElse("нет");
        return startTitle + " -> " + endTitle;
    }

    private String rideText(Ride ride) throws SQLException {
        Driver driver = drivers.findById(ride.driverId()).orElse(null);
        return "Поездка{id=%d, водитель=%s, начало=%s, окончание=%s}".formatted(
                ride.id(),
                driver != null ? driver.fullName() : "нет",
                ride.startTime(),
                ride.endTime());
    }
    private static void printQuery(String sql,String[] headers,int[] widths) throws SQLException {
        for(int i=0;i<headers.length;i++)System.out.printf("%-"+widths[i]+"s",headers[i]);System.out.println();
        try(Connection c=ConnectionManager.getConnection();Statement s=c.createStatement();ResultSet rs=s.executeQuery(sql)){
            while(rs.next()){for(int i=0;i<headers.length;i++){Object value=rs.getObject(i+1);System.out.printf("%-"+widths[i]+"s",value==null?"-":value);}System.out.println();}
        }
    }
}
