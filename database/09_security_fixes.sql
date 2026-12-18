-- =====================================================================
-- ТехноСклад: исправления по итогам аудита безопасности (схема project)
-- Запускается владельцем БД вручную при готовности:
--   psql -v ON_ERROR_STOP=1 -1 -f db/09_security_fixes.sql
-- Идемпотентный скрипт: безопасен при повторном запуске.
-- =====================================================================
SET search_path TO project;

-- 1. Единый тип с часовым поясом (TIMESTAMPTZ) для сеансов, блокировок и аудита,
--    чтобы не возникало расхождения при разных часовых поясах сервера приложения и БД.
ALTER TABLE sessions
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE current_setting('TimeZone'),
    ALTER COLUMN expires_at TYPE TIMESTAMPTZ USING expires_at AT TIME ZONE current_setting('TimeZone');

ALTER TABLE app_users
    ALTER COLUMN locked_until TYPE TIMESTAMPTZ USING locked_until AT TIME ZONE current_setting('TimeZone'),
    ALTER COLUMN last_seen    TYPE TIMESTAMPTZ USING last_seen    AT TIME ZONE current_setting('TimeZone'),
    ALTER COLUMN created_at   TYPE TIMESTAMPTZ USING created_at   AT TIME ZONE current_setting('TimeZone');

ALTER TABLE audit_log
    ALTER COLUMN at TYPE TIMESTAMPTZ USING at AT TIME ZONE current_setting('TimeZone');

-- 2. Защита от нулевой цены продажи при 99% скидке на копеечный товар (sp_sell)
CREATE OR REPLACE PROCEDURE sp_sell(p_position_id INTEGER, p_quantity INTEGER, p_user_id INTEGER, INOUT p_sale_id INTEGER DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE r RECORD; v_price NUMERIC; v_disc NUMERIC; v_unit NUMERIC;
BEGIN
    IF p_quantity IS NULL OR p_quantity < 1 OR p_quantity > 999 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Количество — от 1 до 999', HINT = 'VALIDATION';
    END IF;
    SELECT sp.id, sp.batch_id, b.model_id, sp.location_id, sp.arrival_date, sp.quantity, m.article, pr.name AS product INTO r
    FROM stock_positions sp JOIN batches b ON b.id = sp.batch_id JOIN models m ON m.id = b.model_id
    JOIN products pr ON pr.id = m.product_id
    WHERE sp.id = p_position_id FOR UPDATE OF sp;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Товар на этом месте закончился', HINT = 'NOT_FOUND';
    END IF;
    IF p_quantity > r.quantity THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = format('Осталось только %s шт.', r.quantity), HINT = 'NOT_ENOUGH';
    END IF;
    SELECT price_rub INTO v_price FROM v_current_price WHERE model_id = r.model_id;
    IF v_price IS NULL THEN
        RAISE EXCEPTION USING ERRCODE = 'TS409', MESSAGE = 'У товара не указана цена', HINT = 'NO_PRICE';
    END IF;
    SELECT percent INTO v_disc FROM v_active_discount WHERE model_id = r.model_id;
    v_disc := COALESCE(v_disc, 0);
    v_unit := ROUND(v_price * (1 - v_disc / 100), 2);
    IF v_unit < 0.01 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Итоговая цена со скидкой меньше 0,01 ₽', HINT = 'PRICE_TOO_LOW';
    END IF;

    INSERT INTO sales(model_id, batch_id, location_id, arrival_date, article, product, quantity, price_rub, discount_pct, seller_id)
    VALUES (r.model_id, r.batch_id, r.location_id, r.arrival_date, r.article, r.product, p_quantity, v_unit, v_disc, p_user_id)
    RETURNING id INTO p_sale_id;

    PERFORM fn_ts_context(p_user_id, NULL, 'SALE', 'Продажа №' || p_sale_id);
    IF p_quantity = r.quantity THEN DELETE FROM stock_positions WHERE id = r.id;
    ELSE UPDATE stock_positions SET quantity = quantity - p_quantity WHERE id = r.id;
    END IF;
    PERFORM fn_ts_context(p_user_id);
END $$;

-- 3. Защита от коллизии номера партии при удалении старых партий (sp_receive)
CREATE OR REPLACE PROCEDURE sp_receive(p_model_id INTEGER, p_location_id INTEGER, p_quantity INTEGER, p_manufacture_date DATE,
                                       p_user_id INTEGER, INOUT p_batch_number VARCHAR DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE v_type VARCHAR; v_made DATE; v_warranty SMALLINT; v_n INTEGER; v_batch INTEGER;
BEGIN
    IF p_quantity IS NULL OR p_quantity < 1 OR p_quantity > 9999 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Количество — от 1 до 9999', HINT = 'VALIDATION';
    END IF;
    IF p_manufacture_date > CURRENT_DATE THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Дата не может быть в будущем', HINT = 'VALIDATION';
    END IF;
    PERFORM 1 FROM models WHERE id = p_model_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Товар не найден', HINT = 'NOT_FOUND';
    END IF;
    SELECT t.name INTO v_type FROM locations l JOIN location_types t ON t.id = l.type_id WHERE l.id = p_location_id;
    IF v_type IS NULL THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Неизвестное место хранения', HINT = 'UNKNOWN_LOCATION';
    END IF;
    IF v_type <> 'склад' THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Товар принимают на склад', HINT = 'NOT_WAREHOUSE';
    END IF;

    SELECT manufacture_date, warranty_months INTO v_made, v_warranty FROM batches
    WHERE model_id = p_model_id ORDER BY manufacture_date DESC, id DESC LIMIT 1;
    SELECT count(*) + 1 INTO v_n FROM batches WHERE model_id = p_model_id;
    LOOP
        p_batch_number := 'П-' || extract(YEAR FROM CURRENT_DATE)::INTEGER || '-' || p_model_id || '-' || v_n;
        EXIT WHEN NOT EXISTS (SELECT 1 FROM batches WHERE model_id = p_model_id AND batch_number = p_batch_number);
        v_n := v_n + 1;
    END LOOP;
    INSERT INTO batches(model_id, batch_number, manufacture_date, warranty_months)
    VALUES (p_model_id, p_batch_number, COALESCE(p_manufacture_date, v_made, CURRENT_DATE), COALESCE(v_warranty, 12))
    RETURNING id INTO v_batch;

    PERFORM fn_ts_context(p_user_id, NULL, 'RECEIPT', 'Партия ' || p_batch_number);
    INSERT INTO stock_positions(batch_id, location_id, arrival_date, quantity) VALUES (v_batch, p_location_id, CURRENT_DATE, p_quantity);
    PERFORM fn_ts_context(p_user_id);
END $$;

REVOKE EXECUTE ON PROCEDURE sp_sell(INTEGER, INTEGER, INTEGER, INTEGER) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_receive(INTEGER, INTEGER, INTEGER, DATE, INTEGER, VARCHAR) FROM PUBLIC;
