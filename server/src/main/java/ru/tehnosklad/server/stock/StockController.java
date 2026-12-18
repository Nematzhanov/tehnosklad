package ru.tehnosklad.server.stock;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.catalog.CatalogDtos.Product;
import ru.tehnosklad.server.catalog.CatalogService;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Складские операции кладовщика: приёмка, списание, инвентаризация и журнал движения товара.
 * Сами операции — процедуры БД sp_receive, sp_write_off, sp_adjust: позиция блокируется (FOR UPDATE),
 * а каждое изменение остатка записывает в журнал триггер stock_journal. Права ролей проверяет сервер.
 */
@RestController
@RequestMapping("/api/stock")
@Validated
public class StockController {
    /** Причины списания. Совпадают со списком в приложении; другие сервер не примет. */
    public static final List<String> WRITE_OFF_REASONS = List.of(
            "Брак", "Повреждение при хранении", "Повреждение при перевозке", "Недостача", "Возврат поставщику");

    private final JdbcClient db;
    private final CatalogService catalog;
    private final Audit audit;

    public StockController(JdbcClient db, CatalogService catalog, Audit audit) {
        this.db = db; this.catalog = catalog; this.audit = audit;
    }

    public record ReceiveInput(@Positive int modelId, @Positive int locationId,
                               @Min(value = 1, message = "Больше нуля") @Max(value = 9999, message = "Не больше 9999") int quantity,
                               @PastOrPresent(message = "Дата не может быть в будущем") LocalDate manufactureDate) {}

    public record WriteOffInput(@Positive int positionId, @Min(value = 1, message = "Больше нуля") @Max(99999) int quantity,
                                @NotBlank(message = "Укажите причину") String reason) {}

    public record AdjustInput(@Positive int positionId, @Min(value = 0, message = "Не меньше нуля") @Max(99999) int actualQuantity) {}

    public record Operation(int id, String op, Integer modelId, String article, String product, String from, String to,
                            int quantity, String reason, String user, OffsetDateTime at) {}

    // ---------------------------------------------------------------- приёмка
    @PostMapping("/receive")
    @PreAuthorize("hasAnyRole('ADMIN','KEEPER')")
    @Transactional
    public Product receive(@Valid @RequestBody ReceiveInput in, @AuthenticationPrincipal CurrentUser me) {
        String number = db.sql("CALL sp_receive(:m, :l, :q, :d, :u, NULL)")
                .param("m", in.modelId()).param("l", in.locationId()).param("q", in.quantity())
                .param("d", in.manufactureDate()).param("u", me.id()).query(String.class).single();
        audit.log(me.id(), "STOCK_RECEIPT", number + " · " + in.quantity() + " шт.");
        return catalog.product(in.modelId());
    }

    // ---------------------------------------------------------------- списание
    @PostMapping("/write-off")
    @PreAuthorize("hasAnyRole('ADMIN','KEEPER')")
    @Transactional
    public Product writeOff(@Valid @RequestBody WriteOffInput in, @AuthenticationPrincipal CurrentUser me) {
        if (!WRITE_OFF_REASONS.contains(in.reason())) throw ApiException.badRequest("UNKNOWN_REASON", "Неизвестная причина списания");
        int model = db.sql("CALL sp_write_off(:pos, :q, :r, :u, NULL)")
                .param("pos", in.positionId()).param("q", in.quantity()).param("r", in.reason()).param("u", me.id())
                .query(Integer.class).single();
        audit.log(me.id(), "STOCK_WRITE_OFF", "позиция " + in.positionId() + " · " + in.quantity() + " шт. · " + in.reason());
        return catalog.product(model);
    }

    // ---------------------------------------------------------------- инвентаризация
    @PostMapping("/adjust")
    @PreAuthorize("hasAnyRole('ADMIN','KEEPER')")
    @Transactional
    public Product adjust(@Valid @RequestBody AdjustInput in, @AuthenticationPrincipal CurrentUser me) {
        record R(int model, int old) {}
        R r = db.sql("CALL sp_adjust(:pos, :q, :u, NULL, NULL)").param("pos", in.positionId()).param("q", in.actualQuantity()).param("u", me.id())
                .query((rs, i) -> new R(rs.getInt(1), rs.getInt(2))).single();
        audit.log(me.id(), "STOCK_ADJUST", "позиция " + in.positionId() + " · " + r.old() + " → " + in.actualQuantity());
        return catalog.product(r.model());
    }

    // ---------------------------------------------------------------- журнал
    @GetMapping("/operations")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD','KEEPER')")
    public List<Operation> operations(@RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return db.sql("""
                SELECT o.id, o.op, o.model_id, o.article, o.product, lf.name, lt.name, o.quantity, o.reason, u.full_name, o.at
                FROM stock_operations o LEFT JOIN locations lf ON lf.id = o.from_location_id LEFT JOIN locations lt ON lt.id = o.to_location_id
                LEFT JOIN app_users u ON u.id = o.user_id
                WHERE o.at >= (CURRENT_DATE - (:days - 1))::timestamptz ORDER BY o.at DESC, o.id DESC LIMIT 500""")
                .param("days", days)
                .query((rs, i) -> new Operation(rs.getInt(1), rs.getString(2), (Integer) rs.getObject(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getString(7), rs.getInt(8), rs.getString(9), rs.getString(10), rs.getObject(11, OffsetDateTime.class)))
                .list();
    }
}
