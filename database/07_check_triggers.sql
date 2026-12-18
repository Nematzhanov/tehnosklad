-- Проверка триггеров и процедур 07_db_logic.sql. Всё в одной транзакции и откатывается (ROLLBACK):
-- реальные данные не меняются. Запуск: psql -f db/07_check_triggers.sql
SET search_path TO project;
BEGIN;
CREATE TEMP TABLE pos AS
    SELECT sp.id, sp.quantity FROM stock_positions sp JOIN locations l ON l.id = sp.location_id
    JOIN location_types t ON t.id = l.type_id WHERE t.name = 'склад' AND sp.quantity >= 3 ORDER BY sp.id LIMIT 1;
CREATE TEMP TABLE adm AS SELECT id FROM app_users WHERE role = 'ADMIN' ORDER BY id LIMIT 1;
SELECT (SELECT id FROM pos) AS pid, (SELECT id FROM adm) AS uid \gset

\echo '1) попытка уйти в минус:'
DO $$ BEGIN
    UPDATE stock_positions SET quantity = -1 WHERE id = (SELECT id FROM pos);
    RAISE NOTICE 'ОШИБКИ НЕТ — триггер не сработал';
EXCEPTION WHEN SQLSTATE 'TS400' THEN RAISE NOTICE 'ошибка %: %', SQLSTATE, SQLERRM;
END $$;

\echo '2) списание через процедуру: сколько строк добавилось в stock_operations'
SELECT count(*) AS before FROM stock_operations \gset
CALL sp_write_off(:pid, 1, 'Брак', :uid);
SELECT count(*) - :before AS new_rows, (SELECT op || ' · ' || quantity || ' шт. · ' || reason FROM stock_operations ORDER BY id DESC LIMIT 1) AS last
FROM stock_operations;

\echo '3) перемещение в зал (два изменения остатка — одна строка MOVE)'
SELECT count(*) AS before FROM stock_operations \gset
CALL sp_move(:pid, 3, 1, :uid);
SELECT count(*) - :before AS new_rows, (SELECT op || ' · из ' || from_location_id || ' в ' || to_location_id FROM stock_operations ORDER BY id DESC LIMIT 1) AS last
FROM stock_operations;

\echo '4) продажа и отмена'
SELECT count(*) AS before FROM stock_operations \gset
CALL sp_sell(:pid, 1, :uid, NULL);
SELECT id AS sale FROM sales ORDER BY id DESC LIMIT 1 \gset
CALL sp_cancel_sale(:sale, :uid);
SELECT (SELECT count(*) FROM stock_operations) - :before AS new_rows,
       (SELECT string_agg(op || ' ' || quantity || ' шт. · ' || reason, '; ' ORDER BY id) FROM (SELECT * FROM stock_operations ORDER BY id DESC LIMIT 2) x) AS ops;

\echo '5) продать больше, чем есть:'
DO $$ DECLARE p INTEGER := (SELECT id FROM pos); u INTEGER := (SELECT id FROM adm); sale INTEGER; h TEXT; BEGIN
    CALL sp_sell(p, 999, u, sale);
EXCEPTION WHEN SQLSTATE 'TS400' THEN GET STACKED DIAGNOSTICS h = PG_EXCEPTION_HINT; RAISE NOTICE 'ошибка % (%): %', SQLSTATE, h, SQLERRM;
END $$;

\echo '6) изменение остатка в обход приложения — ADJUST'
SELECT count(*) AS before FROM stock_operations \gset
UPDATE stock_positions SET quantity = quantity + 2 WHERE id = (SELECT id FROM pos);
SELECT count(*) - :before AS new_rows, (SELECT op || ' · ' || quantity || ' · ' || reason FROM stock_operations ORDER BY id DESC LIMIT 1) AS last FROM stock_operations;

\echo '7) скидка: конец раньше начала'
DO $$ BEGIN
    INSERT INTO discounts(model_id, reason_id, percent, date_start, date_end) VALUES (1, 1, 10, CURRENT_DATE, CURRENT_DATE - 5);
EXCEPTION WHEN SQLSTATE 'TS400' THEN RAISE NOTICE 'ошибка %: %', SQLSTATE, SQLERRM;
END $$;

\echo '8) журнал действий: курс валюты и скидка от имени администратора'
SELECT fn_ts_context(:uid, '127.0.0.1');
UPDATE currencies SET rate_rub = rate_rub + 1, updated_on = updated_on WHERE code = 'USD';
INSERT INTO discounts(model_id, reason_id, percent, date_start) VALUES (1, 1, 10, CURRENT_DATE + 30);
SELECT action, details, user_id IS NOT NULL AS has_user, ip FROM audit_log ORDER BY id DESC LIMIT 2;
SELECT code, updated_on = CURRENT_DATE AS updated_today FROM currencies WHERE code = 'USD';

\echo '9) событие: закрытие истёкших скидок'
INSERT INTO discounts(model_id, reason_id, percent, date_start, date_end) VALUES (1, 1, 7, CURRENT_DATE - 10, CURRENT_DATE - 1);
SELECT fn_close_expired_discounts() AS closed;
SELECT action, details FROM audit_log ORDER BY id DESC LIMIT 1;

\echo '10) домен артикула'
DO $$ BEGIN
    UPDATE models SET article = 'X''; DROP' WHERE id = 1;
EXCEPTION WHEN check_violation THEN RAISE NOTICE 'ошибка %: %', SQLSTATE, SQLERRM;
END $$;
ROLLBACK;
