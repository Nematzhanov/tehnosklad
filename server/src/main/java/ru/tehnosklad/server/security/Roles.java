package ru.tehnosklad.server.security;

/**
 * Уровни доступа — по образцу розничных и складских систем (1С:Розница, МойСклад):
 * продавец продаёт; кладовщик ведёт склад (приёмка, списание, инвентаризация, перемещение);
 * менеджер магазина отвечает за ассортимент, цены и скидки; руководитель видит всё и подтверждает
 * возвраты и скидки; администратор управляет системой и сотрудниками.
 * Здесь — единственное место, где перечислено, какая роль что может; SecurityConfig и приложение следуют ему.
 */
public final class Roles {
    private Roles() {}

    public static final String[] SELL = {"ADMIN", "MANAGER", "SELLER"};             // продажа
    public static final String[] SALES_VIEW = {"ADMIN", "MANAGER", "HEAD", "SELLER"}; // список продаж (продавец — только свои)
    public static final String[] CANCEL_ANY = {"ADMIN", "MANAGER", "HEAD"};          // отмена любой продажи (возврат)
    public static final String[] STOCK = {"ADMIN", "KEEPER"};                        // приёмка, списание, инвентаризация
    public static final String[] MOVE = {"ADMIN", "KEEPER", "MANAGER"};              // перемещение склад ↔ зал
    public static final String[] DISCOUNT = {"ADMIN", "MANAGER", "HEAD"};            // скидки
    public static final String[] CATALOG = {"ADMIN", "MANAGER"};                     // карточки товаров, цены, фото
    public static final String[] REPORTS = {"ADMIN", "MANAGER", "HEAD", "KEEPER"};   // отчёты по складу и журнал движения
    public static final String[] AUDIT = {"ADMIN", "HEAD"};                          // журнал действий сотрудников

    public static boolean in(String role, String[] group) {
        for (String r : group) if (r.equals(role)) return true;
        return false;
    }
}
