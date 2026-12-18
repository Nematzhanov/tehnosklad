package ru.tehnosklad.server.sales;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;
import ru.tehnosklad.server.security.Roles;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Продажи. Продают продавец, менеджер и администратор. Сама продажа и отмена — процедуры БД sp_sell и sp_cancel_sale:
 * позиция блокируется (FOR UPDATE) — два продавца не продадут последнюю штуку дважды; цена берётся из БД
 * (текущая цена со скидкой), а не из запроса — подменить её нельзя. Права ролей проверяет сервер.
 * Отменить продажу (оформить возврат) может менеджер, руководитель и администратор, продавец — только свою
 * и только в течение 30 минут. Продавец видит только свои продажи, кладовщик продаж не видит.
 */
@RestController
@RequestMapping("/api/sales")
@Validated
public class SalesController {
    private static final int CANCEL_MINUTES = 30;

    private final JdbcClient db;
    private final Audit audit;

    public SalesController(JdbcClient db, Audit audit) { this.db = db; this.audit = audit; }

    public record SaleInput(@Positive int positionId, @Min(value = 1, message = "Больше нуля") @Max(value = 999, message = "Не больше 999") int quantity) {}

    public record Sale(int id, Integer modelId, String article, String product, String location, int quantity,
                       BigDecimal priceRub, BigDecimal discountPct, BigDecimal totalRub, String seller,
                       OffsetDateTime soldAt, boolean canceled, boolean canCancel) {}

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SELLER')")
    @Transactional
    public Sale sell(@Valid @RequestBody SaleInput in, @AuthenticationPrincipal CurrentUser me) {
        // блокировка позиции, цена со скидкой с сервера, остаток и журнал движения — в процедуре sp_sell
        int id = db.sql("CALL sp_sell(:pos, :q, :u, NULL)").param("pos", in.positionId()).param("q", in.quantity()).param("u", me.id())
                .query(Integer.class).single();
        Sale s = one(id, me);
        audit.log(me.id(), "SALE", s.article() + " · " + s.quantity() + " шт. · " + s.totalRub() + " ₽");
        return s;
    }

    /** Продажи за последние days дней (1 — только сегодня), новые сверху. */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD','SELLER')")
    public List<Sale> list(@RequestParam(defaultValue = "1") @Min(1) @Max(90) int days, @AuthenticationPrincipal CurrentUser me) {
        boolean own = "SELLER".equals(me.role());   // продавец видит только свои продажи
        return db.sql("SELECT * FROM fn_sales_report(:days, CAST(:seller AS integer))")
                .param("days", days).param("seller", own ? me.id() : null)
                .query((rs, i) -> row(rs, me)).list();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD','SELLER')")
    @Transactional
    public Sale cancel(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        record S(int qty, Integer seller, OffsetDateTime at, boolean canceled, String article) {}
        S s = db.sql("SELECT quantity, seller_id, sold_at, canceled_at IS NOT NULL, article FROM sales WHERE id = :id").param("id", id)
                .query((rs, i) -> new S(rs.getInt(1), (Integer) rs.getObject(2), rs.getObject(3, OffsetDateTime.class), rs.getBoolean(4), rs.getString(5)))
                .optional().orElse(null);
        // продавец не должен узнавать о существовании и статусе чужих продаж (IDOR-оракул)
        if ("SELLER".equals(me.role()) && (s == null || s.seller() == null || s.seller() != me.id()))
            throw ApiException.forbidden("Отменить можно только свою продажу в течение " + CANCEL_MINUTES + " минут");
        if (s == null) throw ApiException.notFound("Продажа не найдена");
        if (!mayCancel(me, s.seller(), s.at()))
            throw ApiException.forbidden("Отменить можно только свою продажу в течение " + CANCEL_MINUTES + " минут");
        if (s.canceled()) throw ApiException.conflict("ALREADY_CANCELED", "Продажа уже отменена");
        // возврат товара на место под блокировкой и повторные проверки — в процедуре sp_cancel_sale
        db.sql("CALL sp_cancel_sale(:id, :u)").param("id", id).param("u", me.id()).update();
        audit.log(me.id(), "SALE_CANCEL", s.article() + " · " + s.qty() + " шт.");
        return one(id, me);
    }

    // ---------------------------------------------------------------- чтение
    private static final String SELECT = """
            SELECT s.id, s.model_id, s.article, s.product, l.name, s.quantity, s.price_rub, s.discount_pct, s.total_rub,
                   u.full_name, s.sold_at, s.canceled_at IS NOT NULL, s.seller_id
            FROM sales s JOIN locations l ON l.id = s.location_id LEFT JOIN app_users u ON u.id = s.seller_id""";

    private Sale one(int id, CurrentUser me) {
        return db.sql(SELECT + " WHERE s.id = :id").param("id", id).query((rs, i) -> row(rs, me)).single();
    }

    private static Sale row(java.sql.ResultSet rs, CurrentUser me) throws java.sql.SQLException {
        OffsetDateTime at = rs.getObject(11, OffsetDateTime.class);
        boolean canceled = rs.getBoolean(12);
        Integer seller = (Integer) rs.getObject(13);
        return new Sale(rs.getInt(1), (Integer) rs.getObject(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getInt(6),
                rs.getBigDecimal(7), rs.getBigDecimal(8), rs.getBigDecimal(9), rs.getString(10), at, canceled,
                !canceled && mayCancel(me, seller, at));
    }

    private static boolean mayCancel(CurrentUser me, Integer seller, OffsetDateTime at) {
        if (Roles.in(me.role(), Roles.CANCEL_ANY)) return true;
        return "SELLER".equals(me.role()) && seller != null && seller == me.id()
                && at.isAfter(OffsetDateTime.now().minusMinutes(CANCEL_MINUTES));
    }
}
