package ru.tehnosklad.data;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Модели предметной области. Поля повторяют таблицы базы данных из отчёта. */
public final class Model {
    private Model() {}

    public static final String[] CATEGORIES = {"Холодильники", "Стиральные машины", "Видеотехника", "Бытовые приборы"};
    public static final String[] CURRENCIES = {"RUB", "USD", "EUR", "CNY"};
    public static final String[] DISCOUNT_REASONS = {
            "Длительное хранение на складе (более 1 года)", "Длительное хранение на складе (более 2 лет)",
            "Выставочный образец", "Повреждение упаковки", "Сезонная акция", "Снятие модели с производства"};

    public static final String WAREHOUSE = "склад";
    public static final String SHOP = "магазин";

    public static class Param {
        public String name, value;
        public Param(String name, String value) { this.name = name; this.value = value; }
    }

    public static class Location {
        public final int id;
        public final String name, type;
        public Location(String name, String type) { this(0, name, type); }
        public Location(int id, String name, String type) { this.id = id; this.name = name; this.type = type; }
        public boolean isWarehouse() { return WAREHOUSE.equals(type); }
    }

    public static class Product {
        public int id;                       // id модели на сервере (0 — ещё не сохранена)
        public String photo;                 // версия фотографии на сервере или null, если фото нет
        public LocalDate discountFrom, discountTo;      // период действующей скидки; discountTo == null — бессрочно
        public double nextPct;                          // ближайшая запланированная скидка (0 — нет)
        public String nextReason;
        public LocalDate nextFrom, nextTo;
        public String model, name, category, manufacturer, country, currency = "RUB", discountReason;
        public LocalDate manufactureDate;
        public int warrantyMonths;
        public double priceRub, discountPct;
        public double priceCurrency;         // цена в валюте currency — считает представление БД по курсу справочника
        public final List<Param> params = new ArrayList<>();

        public double finalPrice() { return Math.round(priceRub * (1 - discountPct / 100) * 100) / 100.0; }
        public boolean hasDiscount() { return discountPct > 0; }
        public boolean hasNextDiscount() { return nextPct > 0; }
        public LocalDate warrantyUntil() { return manufactureDate.plusMonths(warrantyMonths); }
    }

    public static class Batch {
        public int id;
        public Product product;
        public Location location;
        public int quantity;
        public LocalDate arrivalDate;

        public long daysInStock() { return ChronoUnit.DAYS.between(arrivalDate, LocalDate.now()); }
        public double total() { return quantity * product.finalPrice(); }
        /** 0 — свежая партия, 1 — на складе больше года, 2 — больше двух лет. */
        public int ageLevel() { return ageLevel(LocalDate.now()); }

        /**
         * «Более N лет» — строго больше N календарных лет, как в отчёте сервера: партия, пролежавшая ровно год,
         * ещё не «более года», со следующего дня — уже да.
         */
        public int ageLevel(LocalDate today) {
            if (!location.isWarehouse()) return 0;
            if (arrivalDate.plusYears(2).isBefore(today)) return 2;
            return arrivalDate.plusYears(1).isBefore(today) ? 1 : 0;
        }
    }

    /** Строка отчёта о залежалом товаре — как её вернула функция БД fn_aged_stock. */
    public static class AgedRow {
        public String article, product, category, location;
        public LocalDate arrivalDate;
        public long days;
        public int quantity;
        public double total;
    }

    /** Строка отчёта по функциональному назначению — функция БД fn_stock_by_category. */
    public static class CategoryRow {
        public String category;
        public int models, warehouseQty, shopQty;
        public double total;
    }

    /** Продажа: цена за штуку и сумма — со скидкой, как на момент продажи. */
    public static class Sale {
        public int id, quantity;
        public Integer modelId;
        public String article, product, location, seller;
        public double price, discountPct, total;
        public java.time.LocalDateTime soldAt;
        public boolean canceled, canCancel;
    }

    /** Валюта из справочника: курс — сколько рублей за единицу. */
    public static class Currency {
        public final String code, name;
        public final double rate;
        public final LocalDate updatedOn;   // null — курс ещё не менялся
        public Currency(String code, String name, double rate, LocalDate updatedOn) {
            this.code = code; this.name = name; this.rate = rate; this.updatedOn = updatedOn;
        }
    }

    /** Запись журнала движения товара. quantity у инвентаризации — разница, может быть отрицательной. */
    public static class Operation {
        public String op, article, product, from, to, reason, user;
        public Integer modelId;
        public int quantity;
        public java.time.LocalDateTime at;
    }

    /** Запись журнала действий сотрудников. */
    public static class AuditEntry {
        public String user, action, details;
        public java.time.LocalDateTime at;
    }

    public static final String[] WRITE_OFF_REASONS = {"Брак", "Повреждение при хранении", "Повреждение при перевозке", "Недостача", "Возврат поставщику"};

    /** Роли по возрастанию уровня доступа — как в розничных системах: кассир, кладовщик, управляющий, директор, администратор. */
    public enum Role {
        SELLER("Продавец"), KEEPER("Кладовщик"), MANAGER("Менеджер магазина"), HEAD("Руководитель"), ADMIN("Администратор");
        public final String title;
        Role(String t) { title = t; }
    }

    public static class User {
        public int id;
        public String name, login, password = "", lastSeen;
        public Role role;
        public boolean active = true;
        public boolean mustChangePassword;   // вошёл по временному паролю — нужно задать свой

        public User(int id, String name, String login, Role role, String lastSeen) {
            this.id = id; this.name = name; this.login = login; this.role = role; this.lastSeen = lastSeen;
        }
        public String shortName() {
            String[] p = name.split(" ");
            return p.length > 1 ? p[0] + " " + p[1].charAt(0) + "." : name;
        }
        public String initials() {
            String[] p = name.split(" ");
            return (p[0].substring(0, 1) + (p.length > 1 ? p[1].substring(0, 1) : "")).toUpperCase();
        }
        public boolean isAdmin() { return role == Role.ADMIN; }
        // уровни доступа повторяют сервер (security/Roles): кнопки, которые сервер отклонит, не показываются
        private boolean is(Role... rs) { for (Role r : rs) if (role == r) return true; return false; }
        public boolean canSell() { return is(Role.ADMIN, Role.MANAGER, Role.SELLER); }
        public boolean canSeeSales() { return is(Role.ADMIN, Role.MANAGER, Role.HEAD, Role.SELLER); }
        public boolean ownSalesOnly() { return role == Role.SELLER; }
        public boolean canStock() { return is(Role.ADMIN, Role.KEEPER); }              // приёмка, списание, инвентаризация
        public boolean canMove() { return is(Role.ADMIN, Role.KEEPER, Role.MANAGER); }
        public boolean canDiscount() { return is(Role.ADMIN, Role.MANAGER, Role.HEAD); }
        public boolean canEditProducts() { return is(Role.ADMIN, Role.MANAGER); }      // карточки, цены, фото
        public boolean canDeleteProducts() { return role == Role.ADMIN; }
        public boolean canSeeStockReports() { return role != Role.SELLER; }           // залежалый товар, назначение, движение
        public boolean canSeeAudit() { return is(Role.ADMIN, Role.HEAD); }
    }
}
