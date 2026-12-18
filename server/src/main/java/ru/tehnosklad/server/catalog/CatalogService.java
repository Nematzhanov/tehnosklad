package ru.tehnosklad.server.catalog;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static ru.tehnosklad.server.catalog.CatalogDtos.*;

/**
 * Вся работа с товарами. Все SQL-запросы параметризованы (:имя) — значения из запроса
 * никогда не склеиваются с текстом SQL, поэтому SQL-инъекция невозможна.
 */
@Service
public class CatalogService {
    private final JdbcClient db;
    private final Audit audit;

    public CatalogService(JdbcClient db, Audit audit) {
        this.db = db; this.audit = audit;
    }

    // ---------------------------------------------------------------- чтение
    public Dictionaries dictionaries() {
        return new Dictionaries(
                db.sql("SELECT name FROM categories ORDER BY id").query(String.class).list(),
                db.sql("SELECT m.name, c.name FROM manufacturers m JOIN countries c ON c.id = m.country_id ORDER BY m.name")
                        .query((rs, i) -> new Maker(rs.getString(1), rs.getString(2))).list(),
                db.sql("SELECT l.id, l.name, t.name FROM locations l JOIN location_types t ON t.id = l.type_id ORDER BY l.id")
                        .query((rs, i) -> new Location(rs.getInt(1), rs.getString(2), rs.getString(3))).list(),
                db.sql("SELECT code, name, rate_rub, updated_on FROM currencies ORDER BY id")
                        .query((rs, i) -> new Currency(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getObject(4, LocalDate.class))).list(),
                db.sql("SELECT name FROM discount_reasons ORDER BY id").query(String.class).list());
    }

    private static final String PRODUCT_SQL = """
            SELECT m.id, m.article, p.name, c.name, mf.name, co.name, b.manufacture_date, b.warranty_months,
                   cp.price_rub, cp.currency, cp.price_currency, COALESCE(ad.percent, 0), ad.reason, ph.version,
                   ad.date_start, ad.date_end, nd.percent, nd.reason, nd.date_start, nd.date_end
            FROM models m
            JOIN products p ON p.id = m.product_id
            JOIN categories c ON c.id = p.category_id
            JOIN manufacturers mf ON mf.id = m.manufacturer_id
            JOIN countries co ON co.id = mf.country_id
            LEFT JOIN LATERAL (SELECT manufacture_date, warranty_months FROM batches WHERE model_id = m.id ORDER BY manufacture_date DESC, id DESC LIMIT 1) b ON TRUE
            LEFT JOIN v_current_price cp ON cp.model_id = m.id
            LEFT JOIN v_active_discount ad ON ad.model_id = m.id
            LEFT JOIN model_photos ph ON ph.model_id = m.id
            LEFT JOIN LATERAL (SELECT d.percent, r.name AS reason, d.date_start, d.date_end FROM discounts d
                               JOIN discount_reasons r ON r.id = d.reason_id
                               WHERE d.model_id = m.id AND d.date_start > CURRENT_DATE ORDER BY d.date_start, d.id LIMIT 1) nd ON TRUE
            """;

    private record Base(int id, String article, String name, String category, String maker, String country, LocalDate made,
                        int warranty, BigDecimal price, String currency, BigDecimal priceCur, BigDecimal disc, String reason, String photo,
                        LocalDate discFrom, LocalDate discTo, Discount next) {}

    private List<Base> base(String where, Map<String, Object> params) {
        return db.sql(PRODUCT_SQL + where).params(params).query((rs, i) -> new Base(rs.getInt(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getString(6), rs.getObject(7, LocalDate.class), rs.getInt(8),
                rs.getBigDecimal(9), rs.getString(10), rs.getBigDecimal(11), rs.getBigDecimal(12), rs.getString(13), rs.getString(14),
                rs.getObject(15, LocalDate.class), rs.getObject(16, LocalDate.class),
                rs.getBigDecimal(17) == null ? null : new Discount(rs.getBigDecimal(17), rs.getString(18),
                        rs.getObject(19, LocalDate.class), rs.getObject(20, LocalDate.class)))).list();
    }

    private List<Product> assemble(List<Base> rows) {
        if (rows.isEmpty()) return List.of();
        List<Integer> ids = rows.stream().map(Base::id).toList();
        Map<Integer, List<Param>> params = new HashMap<>();
        db.sql("""
                SELECT pv.model_id, pa.name, pv.value || COALESCE(' ' || pa.unit, '') FROM parameter_values pv
                JOIN parameters pa ON pa.id = pv.parameter_id WHERE pv.model_id IN (:ids) ORDER BY pa.id""")
                .param("ids", ids).query(rs -> { params.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(new Param(rs.getString(2), rs.getString(3))); });
        Map<Integer, List<Position>> pos = new HashMap<>();
        db.sql("""
                SELECT b.model_id, sp.id, l.name, t.name, sp.arrival_date, sp.quantity, CURRENT_DATE - sp.arrival_date
                FROM stock_positions sp JOIN batches b ON b.id = sp.batch_id JOIN locations l ON l.id = sp.location_id
                JOIN location_types t ON t.id = l.type_id WHERE b.model_id IN (:ids) AND sp.quantity > 0
                ORDER BY l.id, sp.arrival_date""")
                .param("ids", ids).query(rs -> {
                    pos.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(new Position(rs.getInt(2), rs.getString(3),
                            rs.getString(4), rs.getObject(5, LocalDate.class), rs.getInt(6), rs.getLong(7)));
                });
        List<Product> out = new ArrayList<>();
        for (Base b : rows) {
            List<Position> ps = pos.getOrDefault(b.id(), List.of());
            int wh = ps.stream().filter(p -> "склад".equals(p.locationType())).mapToInt(Position::quantity).sum();
            int sh = ps.stream().filter(p -> "магазин".equals(p.locationType())).mapToInt(Position::quantity).sum();
            BigDecimal fin = b.price() == null ? BigDecimal.ZERO
                    : b.price().multiply(BigDecimal.ONE.subtract(b.disc().movePointLeft(2))).setScale(2, RoundingMode.HALF_UP);
            out.add(new Product(b.id(), b.article(), b.name(), b.category(), b.maker(), b.country(), b.made(), b.warranty(),
                    b.price(), b.currency(), b.priceCur(), b.disc(), b.reason(), fin, wh, sh,
                    params.getOrDefault(b.id(), List.of()), ps, b.photo(), b.discFrom(), b.discTo(), b.next()));
        }
        return out;
    }

    public List<Product> products() { return assemble(base("ORDER BY c.id, p.name, m.article", Map.of())); }

    public Product product(int id) {
        List<Product> p = assemble(base("WHERE m.id = :id", Map.of("id", id)));
        if (p.isEmpty()) throw ApiException.notFound("Товар не найден");
        return p.get(0);
    }

    // ---------------------------------------------------------------- справочные id
    private int idOf(String table, String name, String what) {
        // имя таблицы — только из фиксированного списка внутри класса, не из запроса клиента
        if (!Set.of("categories", "manufacturers", "discount_reasons").contains(table)) throw new IllegalArgumentException(table);
        return db.sql("SELECT id FROM " + table + " WHERE name = :n").param("n", name).query(Integer.class).optional()
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_" + what, "Неизвестное значение: " + name));
    }

    private BigDecimal rate(String code) {
        return db.sql("SELECT rate_rub FROM currencies WHERE code = :c").param("c", code).query(BigDecimal.class).optional()
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_CURRENCY", "Неизвестная валюта"));
    }

    private int productRow(int categoryId, String name) {
        return db.sql("""
                INSERT INTO products(category_id, name) VALUES (:c, :n)
                ON CONFLICT (category_id, name) DO UPDATE SET name = EXCLUDED.name RETURNING id""")
                .param("c", categoryId).param("n", name.trim()).query(Integer.class).single();
    }

    private void checkDiscount(ProductInput in) {
        boolean has = in.discountPct() != null && in.discountPct().signum() > 0;
        if (has && (in.discountReason() == null || in.discountReason().isBlank()))
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION", "Укажите причину скидки");
    }

    private void insertPrice(int modelId, ProductInput in) {
        rate(in.currency()); // неизвестная валюта → 400; цену в валюте считает представление v_current_price
        db.sql("""
                INSERT INTO prices(model_id, currency_id, price_rub)
                VALUES (:m, (SELECT id FROM currencies WHERE code = :c), :pr)""")
                .param("m", modelId).param("c", in.currency()).param("pr", in.priceRub()).update();
    }

    private void replaceParams(int modelId, List<ParamInput> params) {
        db.sql("DELETE FROM parameter_values WHERE model_id = :m").param("m", modelId).update();
        if (params == null) return;
        record ParamDef(int id, String unit) {}
        for (ParamInput p : params) {
            ParamDef pd = db.sql("""
                    INSERT INTO parameters(name) VALUES (:n) ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name RETURNING id, unit""")
                    .param("n", p.name().trim()).query((rs, i) -> new ParamDef(rs.getInt(1), rs.getString(2))).single();
            String val = p.value().trim();
            // при чтении к значению дописывается единица (parameters.unit) — убираем её обратно, чтобы не дублировать при сохранении
            if (pd.unit() != null && !pd.unit().isBlank() && val.endsWith(" " + pd.unit())) {
                String stripped = val.substring(0, val.length() - pd.unit().length() - 1).trim();
                if (!stripped.isEmpty()) val = stripped;
            }
            db.sql("""
                    INSERT INTO parameter_values(model_id, parameter_id, value) VALUES (:m, :p, :v)
                    ON CONFLICT (model_id, parameter_id) DO UPDATE SET value = EXCLUDED.value""")
                    .param("m", modelId).param("p", pd.id()).param("v", val).update();
        }
    }

    // ---------------------------------------------------------------- изменения
    @Transactional
    public Product create(ProductInput in, CurrentUser me) {
        checkDiscount(in);
        if (in.locationId() == null || in.quantity() == null)
            throw ApiException.badRequest("VALIDATION", "Укажите место хранения и количество");
        int cat = idOf("categories", in.category(), "CATEGORY");
        int maker = idOf("manufacturers", in.manufacturer(), "MANUFACTURER");
        boolean locOk = db.sql("SELECT count(*) FROM locations WHERE id = :id").param("id", in.locationId()).query(Integer.class).single() > 0;
        if (!locOk) throw ApiException.badRequest("UNKNOWN_LOCATION", "Неизвестное место хранения");
        boolean dup = db.sql("SELECT count(*) FROM models WHERE manufacturer_id = :m AND lower(article) = lower(:a)")
                .param("m", maker).param("a", in.article().trim()).query(Integer.class).single() > 0;
        if (dup) throw ApiException.conflict("DUPLICATE", "Такая модель этой фирмы уже есть");

        int modelId = db.sql("INSERT INTO models(product_id, manufacturer_id, article, name) VALUES (:p, :m, :a, :a) RETURNING id")
                .param("p", productRow(cat, in.name())).param("m", maker).param("a", in.article().trim()).query(Integer.class).single();
        String num = "П-" + LocalDate.now().getYear() + "-" + String.format("%03d", modelId);
        int batch = db.sql("""
                INSERT INTO batches(model_id, batch_number, manufacture_date, warranty_months) VALUES (:m, :n, :d, :w) RETURNING id""")
                .param("m", modelId).param("n", num).param("d", in.manufactureDate()).param("w", in.warrantyMonths()).query(Integer.class).single();
        audit.context(me.id(), "RECEIPT", "Партия " + num);   // для триггеров: приёмка в журнал движения, цена и скидка — в журнал действий
        db.sql("INSERT INTO stock_positions(batch_id, location_id, arrival_date, quantity) VALUES (:b, :l, CURRENT_DATE, :q)")
                .param("b", batch).param("l", in.locationId()).param("q", in.quantity()).update();
        insertPrice(modelId, in);
        if (in.discountPct() != null && in.discountPct().signum() > 0)
            insertDiscount(modelId, in.discountPct(), in.discountReason(), LocalDate.now(), null);
        replaceParams(modelId, in.params());
        audit.log(me.id(), "PRODUCT_CREATE", in.article());
        return product(modelId);
    }

    @Transactional
    public Product update(int id, ProductInput in, CurrentUser me) {
        Product old = product(id);
        audit.context(me.id());   // смену цены и скидки запишут триггеры
        checkDiscount(in);
        int cat = idOf("categories", in.category(), "CATEGORY");
        int maker = idOf("manufacturers", in.manufacturer(), "MANUFACTURER");
        boolean dup = db.sql("SELECT count(*) FROM models WHERE manufacturer_id = :m AND lower(article) = lower(:a) AND id <> :id")
                .param("m", maker).param("a", in.article().trim()).param("id", id).query(Integer.class).single() > 0;
        if (dup) throw ApiException.conflict("DUPLICATE", "Такая модель этой фирмы уже есть");
        db.sql("UPDATE models SET product_id = :p, manufacturer_id = :m, article = :a, name = :a WHERE id = :id")
                .param("p", productRow(cat, in.name())).param("m", maker).param("a", in.article().trim()).param("id", id).update();
        db.sql("""
                UPDATE batches SET manufacture_date = :d, warranty_months = :w
                WHERE id = (SELECT id FROM batches WHERE model_id = :id ORDER BY manufacture_date DESC, id DESC LIMIT 1)""")
                .param("d", in.manufactureDate()).param("w", in.warrantyMonths()).param("id", id).update();
        if (old.priceRub() == null || old.priceRub().compareTo(in.priceRub()) != 0 || !in.currency().equals(old.currency()))
            insertPrice(id, in);
        BigDecimal pct = in.discountPct() == null ? BigDecimal.ZERO : in.discountPct();
        String newReason = in.discountReason() == null || in.discountReason().isBlank() ? null : in.discountReason().trim();
        String oldReason = old.discountReason() == null || old.discountReason().isBlank() ? null : old.discountReason().trim();
        boolean discountChanged = pct.compareTo(old.discountPct()) != 0 || (pct.signum() > 0 && !Objects.equals(newReason, oldReason));
        if (discountChanged) {
            // при редактировании карточки не трогаем запланированные будущие скидки, если скидку просто снимают или меняют текущую
            endActiveDiscounts(id, LocalDate.now());
            if (pct.signum() > 0) insertDiscount(id, pct, newReason, LocalDate.now(), old.discountTo());
        }
        replaceParams(id, in.params());
        audit.log(me.id(), "PRODUCT_UPDATE", in.article());
        return product(id);
    }

    @Transactional
    public void delete(int id, CurrentUser me) {
        Product p = product(id);
        db.sql("DELETE FROM models WHERE id = :id").param("id", id).update();
        audit.log(me.id(), "PRODUCT_DELETE", p.article());
    }

    /** Закрывает только действующую на дату from скидку, не удаляя будущие запланированные скидки. */
    private void endActiveDiscounts(int modelId, LocalDate from) {
        db.sql("DELETE FROM discounts WHERE model_id = :m AND date_start = :f").param("m", modelId).param("f", from).update();
        db.sql("""
                UPDATE discounts SET date_end = CAST(:f AS date) - 1
                WHERE model_id = :m AND date_start < :f AND (date_end IS NULL OR date_end >= :f)""")
                .param("m", modelId).param("f", from).update();
    }

    /**
     * Освобождает место для скидки, начинающейся с даты from: скидки, начинающиеся с этой даты и позже, удаляются,
     * более ранние заканчиваются накануне. История прошедших скидок сохраняется.
     */
    private void endDiscounts(int modelId, LocalDate from) {
        db.sql("DELETE FROM discounts WHERE model_id = :m AND date_start >= :f").param("m", modelId).param("f", from).update();
        db.sql("""
                UPDATE discounts SET date_end = CAST(:f AS date) - 1
                WHERE model_id = :m AND date_start < :f AND (date_end IS NULL OR date_end >= :f)""")
                .param("m", modelId).param("f", from).update();
    }

    private void insertDiscount(int modelId, BigDecimal pct, String reason, LocalDate from, LocalDate to) {
        int rid = idOf("discount_reasons", reason, "REASON");
        db.sql("INSERT INTO discounts(model_id, reason_id, percent, date_start, date_end) VALUES (:m, :r, :p, :f, :t)")
                .param("m", modelId).param("r", rid).param("p", pct).param("f", from).param("t", to).update();
    }

    @Transactional
    public Product setDiscount(int id, DiscountInput in, CurrentUser me) {
        product(id);
        LocalDate today = LocalDate.now();
        LocalDate from = in.dateFrom() == null ? today : in.dateFrom();
        if (from.isBefore(today)) throw ApiException.badRequest("DATE_FROM", "Скидка не может начинаться в прошлом");
        if (from.isAfter(today.plusYears(1))) throw ApiException.badRequest("DATE_FROM", "Начало скидки — не дальше чем через год");
        if (in.dateTo() != null && in.dateTo().isBefore(from)) throw ApiException.badRequest("DATE_TO", "Скидка заканчивается раньше, чем начинается");
        if (in.dateTo() != null && in.dateTo().isAfter(from.plusYears(2))) throw ApiException.badRequest("DATE_TO", "Скидка — не дольше двух лет");
        audit.context(me.id());   // DISCOUNT_SET / DISCOUNT_REMOVE пишет триггер audit_discounts
        endDiscounts(id, from);
        insertDiscount(id, in.percent(), in.reason(), from, in.dateTo());
        return product(id);
    }

    @Transactional
    public Currency setRate(String code, RateInput in, CurrentUser me) {
        if ("RUB".equals(code)) throw ApiException.badRequest("RUB_RATE", "Курс рубля всегда равен 1");
        audit.context(me.id());   // дату курса ставит триггер touch_currencies, запись CURRENCY_RATE — audit_currencies
        int n = db.sql("UPDATE currencies SET rate_rub = :r WHERE code = :c").param("r", in.rateRub()).param("c", code).update();
        if (n == 0) throw ApiException.notFound("Валюта не найдена");
        return dictionaries().currencies().stream().filter(c -> c.code().equals(code)).findFirst().orElseThrow();
    }

    @Transactional
    public Product removeDiscount(int id, CurrentUser me) {
        product(id);
        audit.context(me.id());
        endDiscounts(id, LocalDate.now());
        return product(id);
    }

    /** Перемещение — процедура sp_move: источник блокируется (FOR UPDATE), два одновременных запроса не уведут количество в минус. */
    @Transactional
    public Product move(MoveInput in, CurrentUser me) {
        int model = db.sql("CALL sp_move(:pos, :to, :q, :u, NULL)")
                .param("pos", in.positionId()).param("to", in.toLocationId()).param("q", in.quantity()).param("u", me.id())
                .query(Integer.class).single();
        audit.log(me.id(), "STOCK_MOVE", "позиция " + in.positionId() + " → место " + in.toLocationId() + ", " + in.quantity() + " шт.");
        return product(model);
    }

    // ---------------------------------------------------------------- отчёты
    /**
     * Товар на складе «более N лет» — строго больше N календарных лет: партия, пролежавшая ровно год,
     * в отчёт «более 1 года» не попадает, со следующего дня — попадает. «Более 1 года» не включает «более 2 лет».
     * Приложение считает так же (Model.Batch.ageLevel). Сам отбор — функция БД fn_aged_stock.
     */
    public List<AgedRow> aged(int years) {
        return db.sql("SELECT * FROM fn_aged_stock(:y)").param("y", years)
                .query((rs, i) -> new AgedRow(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getObject(6, LocalDate.class), rs.getLong(7), rs.getInt(8), rs.getBigDecimal(9))).list();
    }

    public List<CategoryRow> byCategory() {
        return db.sql("SELECT * FROM fn_stock_by_category()")
                .query((rs, i) -> new CategoryRow(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getBigDecimal(5))).list();
    }
}
