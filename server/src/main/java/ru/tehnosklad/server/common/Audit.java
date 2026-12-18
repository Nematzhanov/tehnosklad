package ru.tehnosklad.server.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Журнал важных действий: вход, изменения товаров, фото, продажи и склад. Изменения цен, скидок, курсов и сотрудников
 * пишут в журнал триггеры БД (07_db_logic.sql) — сервер лишь сообщает им, кто действует (context).
 */
@Component
public class Audit {
    private final JdbcClient db;

    public Audit(JdbcClient db) { this.db = db; }

    /**
     * Кто действует в текущей транзакции — для триггеров журнала (цены, скидки, курсы, сотрудники, остатки).
     * op и reason — вид складской операции и её причина, если транзакция меняет остатки напрямую.
     * Вызывать внутри @Transactional до изменений: переменные живут до конца транзакции.
     */
    public void context(int userId, String op, String reason) {
        db.sql("SELECT fn_ts_context(:u, :ip, :op, :r)").param("u", userId).param("ip", ip()).param("op", op).param("r", reason)
                .query((rs, i) -> 0).single();
    }

    public void context(int userId) { context(userId, null, null); }

    private static String ip() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
            HttpServletRequest r = a.getRequest();
            return r.getRemoteAddr();
        }
        return null;
    }

    public void log(Integer userId, String action, String details) {
        String ip = ip();
        db.sql("INSERT INTO audit_log(user_id, action, details, ip) VALUES (:u, :a, :d, :ip)")
                .param("u", userId).param("a", action)
                .param("d", details == null ? null : details.length() > 500 ? details.substring(0, 500) : details)
                .param("ip", ip).update();
    }
}
