package com.carpooling;

import com.carpooling.db.ConnectionManager;
import com.carpooling.db.SchemaInitializer;
import com.carpooling.service.BusinessQueryService;
import com.carpooling.service.CrudDemoService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        System.out.println("=== Carpooling JDBC ===");
        try {
            if (args.length > 0 && "--init".equalsIgnoreCase(args[0])) {
                SchemaInitializer.initialize();
                System.out.println("Схема carpooling пересоздана.");
            }
            interactiveMode();
        } catch (Exception e) {
            System.err.println("Ошибка приложения: " + e.getMessage());
        } finally {
            ConnectionManager.close();
        }
    }

    private static void interactiveMode() {
        CrudDemoService crud = new CrudDemoService();
        BusinessQueryService queries = new BusinessQueryService();
        try (Scanner scanner = new Scanner(System.in)) {
            while (true) {
                System.out.print("""

                        ========================================
                              Консольное меню карпулинга
                        ========================================
                        [1] Таблица drivers
                        [2] Таблица passengers
                        [3] Таблица rides
                        [4] Таблица points
                        [5] Таблица endpoints
                        [6] Таблица bookings
                        [7] Таблица feedbacks
                        [8] Демонстрация CRUD
                        [9] Команды бизнес-запросов
                        [0] Выход
                        > """);
                switch (choice(scanner, 0, 9)) {
                    case 1 -> driversMenu(scanner, crud);
                    case 2 -> passengersMenu(scanner, crud);
                    case 3 -> ridesMenu(scanner, crud); // 2026-04-12T15:00:00+00:00
                    case 4 -> pointsMenu(scanner, crud);
                    case 5 -> endpointsMenu(scanner, crud);
                    case 6 -> bookingsMenu(scanner, crud);
                    case 7 -> feedbacksMenu(scanner, crud);
                    case 8 -> run(scanner, crud::runAll);
                    case 9 -> businessMenu(scanner, queries);
                    case 0 -> { System.out.println("Работа завершена."); return; }
                }
            }
        }
    }

    private static void driversMenu(Scanner s, CrudDemoService c) {
        while (true) {
            tableMenu("drivers", List.of("Показать всех водителей", "Добавить водителя", "Обновить водителя", "Удалить водителя"));
            switch (choice(s,0,4)) {
                case 1 -> run(s,c::listDrivers);
                case 2 -> run(s,()->c.createDriver(line(s,"Марка и модель авто: "),line(s,"Имя: "),line(s,"Отчество: "),line(s,"Фамилия: "),small(s,"Количество мест: ")));
                case 3 -> run(s,()->c.updateDriver(integer(s,"ID водителя: "),line(s,"Новая марка и модель авто: "),line(s,"Новое имя: "),line(s,"Новое отчество: "),line(s,"Новая фамилия: "),small(s,"Новое количество мест: ")));
                case 4 -> run(s,()->c.deleteDriver(integer(s,"ID водителя: ")));
                case 0 -> { return; }
            }
        }
    }

    private static void passengersMenu(Scanner s, CrudDemoService c) {
        while (true) {
            tableMenu("passengers",List.of("Показать всех пассажиров","Добавить пассажира","Обновить пассажира","Удалить пассажира"));
            switch(choice(s,0,4)){
                case 1->run(s,c::listPassengers);
                case 2->run(s,()->c.createPassenger(line(s,"Имя: "),line(s,"Отчество: "),line(s,"Фамилия: ")));
                case 3->run(s,()->c.updatePassenger(integer(s,"ID пассажира: "),line(s,"Новое имя: "),line(s,"Новое отчество: "),line(s,"Новая фамилия: ")));
                case 4->run(s,()->c.deletePassenger(integer(s,"ID пассажира: ")));
                case 0->{return;}
            }
        }
    }

    private static void ridesMenu(Scanner s, CrudDemoService c) {
        while(true){
            tableMenu("rides",List.of("Показать все поездки","Добавить поездку","Обновить поездку","Удалить поездку"));
            switch(choice(s,0,4)){
                case 1->run(s,c::listRides);
                case 2->run(s,()->c.createRide(integer(s,"ID водителя: "),dateTime(s,"Дата и время старта (пример 2026-07-20T07:00:00+03:00): "),dateTime(s,"Дата и время окончания: ")));
                case 3->run(s,()->c.updateRide(integer(s,"ID поездки: "),integer(s,"Новый ID водителя: "),dateTime(s,"Новое время старта: "),dateTime(s,"Новое время окончания: ")));
                case 4->run(s,()->c.deleteRide(integer(s,"ID поездки: ")));
                case 0->{return;}
            }
        }
    }

    private static void pointsMenu(Scanner s, CrudDemoService c) {
        while(true){
            tableMenu("points",List.of("Показать все точки маршрута","Добавить точку","Обновить точку","Удалить точку"));
            switch(choice(s,0,4)){
                case 1->run(s,c::listPoints);
                case 2->run(s,()->c.addPoint(integer(s,"ID поездки: "),line(s,"Город: "),dateTime(s,"Дата прибытия (пример 2026-04-11T18:00:00+00:00): "),decimal(s,"Широта: "),decimal(s,"Долгота: ")));
                case 3->run(s,()->c.updatePoint(integer(s,"ID точки: "),line(s,"Новый город: "),dateTime(s,"Новая дата прибытия: "),decimal(s,"Новая широта: "),decimal(s,"Новая долгота: ")));
                case 4->run(s,()->c.deletePoint(integer(s,"ID точки: ")));
                case 0->{return;}
            }
        }
    }

    private static void endpointsMenu(Scanner s, CrudDemoService c) {
        while(true){
            tableMenu("endpoints",List.of("Показать начальные и конечные точки","Создать или обновить endpoints автоматически","Удалить endpoints для поездки"));
            switch(choice(s,0,3)){
                case 1->run(s,c::listEndpoints);
                case 2->run(s,()->c.setEndpoint(integer(s,"ID поездки: ")));
                case 3->run(s,()->c.deleteEndpoint(integer(s,"ID поездки: ")));
                case 0->{return;}
            }
        }
    }

    private static void bookingsMenu(Scanner s, CrudDemoService c) {
        while(true){
            tableMenu("bookings",List.of("Показать все бронирования","Добавить бронирование","Обновить бронирование","Отменить бронирование","Удалить бронирование"));
            switch(choice(s,0,5)){
                case 1->run(s,c::listBookings);
                case 2->run(s,()->createBooking(s,c));
                case 3->run(s,()->c.updateBooking(integer(s,"ID бронирования: "),decimal(s,"Новая стоимость: "),bool(s,"Активно? (true/false): ")));
                case 4->run(s,()->c.cancelBooking(integer(s,"ID бронирования: ")));
                case 5->run(s,()->c.deleteBooking(integer(s,"ID бронирования: ")));
                case 0->{return;}
            }
        }
    }

    private static void createBooking(Scanner scanner, CrudDemoService crud) throws Exception {
        int passengerId = integer(scanner, "ID пассажира: ");
        int rideId = integer(scanner, "ID поездки: ");

        System.out.println("[1] Забронировать весь маршрут");
        System.out.println("[2] Забронировать часть маршрута");
        int routeChoice = choice(scanner, 1, 2);

        Integer startPointId = null;
        Integer endPointId = null;
        if (routeChoice == 2) {
            startPointId = integer(scanner, "ID начальной точки: ");
            endPointId = integer(scanner, "ID конечной точки: ");
        }

        BigDecimal cost = decimal(scanner, "Стоимость: ");
        crud.createBooking(passengerId, rideId, startPointId, endPointId, cost);
    }

    private static void feedbacksMenu(Scanner s, CrudDemoService c) {
        while(true){
            tableMenu("feedbacks",List.of("Показать все отзывы","Добавить отзыв пассажира водителю","Добавить отзыв водителя пассажиру","Обновить рейтинг","Удалить отзыв"));
            switch(choice(s,0,5)){
                case 1->run(s,c::listFeedbacks);
                case 2->run(s,()->c.passengerToDriverFeedback(integer(s,"ID поездки: "),integer(s,"ID пассажира-отправителя: "),integer(s,"ID водителя-получателя: "),integer(s,"Рейтинг 1..5: ")));
                case 3->run(s,()->c.driverToPassengerFeedback(integer(s,"ID поездки: "),integer(s,"ID водителя-отправителя: "),integer(s,"ID пассажира-получателя: "),integer(s,"Рейтинг 1..5: ")));
                case 4->run(s,()->c.updateFeedbackRating(integer(s,"ID отзыва: "),integer(s,"Новый рейтинг 1..5: ")));
                case 5->run(s,()->c.deleteFeedback(integer(s,"ID отзыва: ")));
                case 0->{return;}
            }
        }
    }

    private static void businessMenu(Scanner s, BusinessQueryService q) {
        while(true){
            System.out.print("""

                    == Команды бизнес-запросов ==
                    [1] Найти поездки по участку маршрута
                    [2] Подробная статистика поездки
                    [3] Показать свободные места поездки
                    [4] Рейтинг участников системы
                    [5] Выручка по поездкам
                    [6] Запустить все бизнес-запросы
                    [0] Назад
                    > """);
            switch(choice(s,0,6)){
                case 1->run(s,()->q.findSuitableRides(line(s,"Город отправления: "),line(s,"Город прибытия: "),dateTime(s,"Не раньше (пример 2026-04-01T00:00:00+03:00): ")));
                case 2->run(s,()->q.rideStatistics(integer(s,"ID поездки: ")));
                case 3->run(s,()->q.availableSeatsForRide(integer(s,"ID поездки: ")));
                case 4->run(s,q::participantRatings);
                case 5->run(s,q::rideRevenue);
                case 6->run(s,q::runAll);
                case 0->{return;}
            }
        }
    }

    private static void tableMenu(String table,List<String> items){
        System.out.println("\n== Таблица "+table+" ==");
        for(int i=0;i<items.size();i++)System.out.printf("[%d] %s%n",i+1,items.get(i));
        System.out.println("[0] Назад");System.out.print("> ");
    }

    private static int choice(Scanner s,int min,int max){
        while(true){try{int v=Integer.parseInt(s.nextLine().trim());if(v>=min&&v<=max)return v;}catch(NumberFormatException ignored){}System.out.print("Введите число от "+min+" до "+max+": ");}
    }
    private static String line(Scanner s,String prompt){while(true){System.out.print(prompt);String v=s.nextLine().trim();if(!v.isEmpty())return v;System.out.println("Значение не может быть пустым.");}}
    private static int integer(Scanner s,String prompt){while(true){try{return Integer.parseInt(line(s,prompt));}catch(NumberFormatException e){System.out.println("Введите целое число.");}}}
    private static short small(Scanner s,String prompt){while(true){try{return Short.parseShort(line(s,prompt));}catch(NumberFormatException e){System.out.println("Введите число от -32768 до 32767.");}}}
    private static BigDecimal decimal(Scanner s,String prompt){while(true){try{return new BigDecimal(line(s,prompt).replace(',','.'));}catch(NumberFormatException e){System.out.println("Введите десятичное число.");}}}
    private static OffsetDateTime dateTime(Scanner s,String prompt){while(true){try{return OffsetDateTime.parse(line(s,prompt));}catch(Exception e){System.out.println("Формат: 2026-07-20T07:00:00+03:00");}}}
    private static boolean bool(Scanner s,String prompt){while(true){String v=line(s,prompt).toLowerCase(Locale.ROOT);if(v.equals("true")||v.equals("да")||v.equals("1"))return true;if(v.equals("false")||v.equals("нет")||v.equals("0"))return false;System.out.println("Введите true или false.");}}

    private static void run(Scanner scanner, Action action){
        try{action.run();}catch(Exception e){System.err.println("Ошибка: "+e.getMessage());}
        System.out.print("Нажмите Enter, чтобы продолжить...");scanner.nextLine();
    }

    @FunctionalInterface private interface Action { void run() throws Exception; }
}
