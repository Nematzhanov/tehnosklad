package ru.tehnosklad.server.common;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

/** Журнал действий сотрудников — для руководителя и администратора. */
@RestController
@RequestMapping("/api/audit")
@Validated
public class AuditController {
    private final JdbcClient db;

    public AuditController(JdbcClient db) { this.db = db; }

    public record Entry(int id, String user, String action, String details, OffsetDateTime at) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','HEAD')")
    public List<Entry> list(@RequestParam(defaultValue = "1") @Min(1) @Max(30) int days) {
        return db.sql("""
                SELECT a.id, u.full_name, a.action, a.details, a.at FROM audit_log a LEFT JOIN app_users u ON u.id = a.user_id
                WHERE a.at >= (CURRENT_DATE - (:days - 1))::timestamp ORDER BY a.id DESC LIMIT 500""")
                .param("days", days)
                .query((rs, i) -> new Entry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getTimestamp(5).toInstant().atOffset(OffsetDateTime.now().getOffset()))).list();
    }
}
