package ru.tehnosklad.data;

import java.util.List;

import ru.tehnosklad.data.Model.*;

/**
 * Источник данных приложения — сервер ТехноСклад ({@link ApiRepository}).
 * Методы, которые меняют данные или входят в систему, обращаются к сети — экраны вызывают их через
 * MainActivity.task(), в фоновом потоке. Чтение (products(), batches()…) берёт уже загруженные данные и быстрое.
 */
public interface Repository {
    /** Перечитать данные из источника (для сервера — после входа и после каждого изменения). */
    default void refresh() {}
    /** Завершить сеанс на сервере. */
    default void logout() {}

    // справочники и курсы
    List<Location> locations();
    List<String> manufacturers();
    String countryOf(String manufacturer);
    default List<Currency> currencies() { return List.of(); }
    /** Курс меняет администратор (справочник валют). */
    default void setRate(String code, double rate) { throw new IllegalArgumentException("Недоступно без сервера"); }

    // товары
    List<Product> products();
    Product product(String model);
    Product productById(int id);
    List<Batch> batches();
    List<Batch> batchesOf(Product p);
    int quantity(Product p, String locationType); // locationType == null — везде
    /** Сохраняет новое изделие с первой партией или изменения существующего. Возвращает текст ошибки или null. */
    String saveProduct(Product p, String oldModel, Location firstLocation, int firstQuantity);
    void deleteProduct(Product p);
    /** pct <= 0 — снять скидку (и запланированные). from — с какого дня (не раньше сегодня), to — по какой день, null — бессрочно. */
    void setDiscount(Product p, double pct, String reason, java.time.LocalDate from, java.time.LocalDate to);
    /** Перемещает n единиц из партии в место хранения. Возвращает текст ошибки или null. */
    String move(Batch from, Location to, int n);

    // фотографии моделей (на сервере); без сервера недоступны
    default void setPhoto(Product p, byte[] jpeg) { throw new IllegalArgumentException("Фото доступны только при работе с сервером"); }
    default void deletePhoto(Product p) { throw new IllegalArgumentException("Фото доступны только при работе с сервером"); }

    // продажи
    default void sell(Batch from, int n) { throw new IllegalArgumentException("Недоступно без сервера"); }
    /** Продажи за последние days дней (1 — сегодня). Для сервера — сетевой запрос. */
    default List<Sale> sales(int days) { return List.of(); }
    /** Продажи за сегодня, загруженные вместе с остальными данными. */
    default List<Sale> todaySales() { return List.of(); }
    default void cancelSale(Sale s) { throw new IllegalArgumentException("Недоступно без сервера"); }

    // складские операции и журналы (только сервер)
    default void receive(Product p, Location to, int n) { throw new IllegalArgumentException("Недоступно без сервера"); }
    default void writeOff(Batch b, int n, String reason) { throw new IllegalArgumentException("Недоступно без сервера"); }
    default void adjust(Batch b, int actual) { throw new IllegalArgumentException("Недоступно без сервера"); }
    default List<Operation> operations(int days) { return List.of(); }
    default List<AgedRow> agedStock(int years) { return List.of(); }
    default List<CategoryRow> stockByCategory() { return List.of(); }
    default List<AuditEntry> audit(int days) { return List.of(); }

    // пользователи
    List<User> users();
    /** Возвращает пользователя или бросает исключение с понятным сообщением. */
    User login(String login, String password) throws IllegalArgumentException;
    void setRole(User u, Role r);
    void setActive(User u, boolean active);
    String resetPassword(User u);
    String addUser(String name, String login, Role role);
    void deleteUser(User u);
    default void logoutAll(User u) { }
    default void changePassword(String oldPassword, String newPassword) { throw new IllegalArgumentException("Недоступно без сервера"); }
}
