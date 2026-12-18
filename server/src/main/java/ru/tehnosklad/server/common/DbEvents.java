package ru.tehnosklad.server.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Событие БД: ежедневное закрытие истёкших скидок (fn_close_expired_discounts в 07_db_logic.sql).
 * На сервере БД нет pg_cron, поэтому расписание ведёт сервер приложения: каждый день в 00:05
 * и сразу после запуска — на случай, если в полночь сервер был выключен.
 */
@Component
public class DbEvents {
    private static final Logger log = LoggerFactory.getLogger(DbEvents.class);
    private final JdbcClient db;

    public DbEvents(JdbcClient db) { this.db = db; }

    @Scheduled(cron = "0 5 0 * * *")
    @EventListener(ApplicationReadyEvent.class)
    public void closeExpiredDiscounts() {
        try {
            int n = db.sql("SELECT fn_close_expired_discounts()").query(Integer.class).single();
            if (n > 0) log.info("Закрыто истёкших скидок: {}", n);
        } catch (RuntimeException e) {
            log.warn("Событие закрытия скидок не выполнено: {}", e.getMessage());
        }
    }
}
