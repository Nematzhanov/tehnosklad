-- =====================================================================
-- ТехноСклад: логика в базе данных (схема project)
--   домены, хранимые функции и процедуры, триггеры, событие, индексы.
-- Скрипт можно запускать повторно: CREATE OR REPLACE, IF NOT EXISTS, проверки в DO-блоках.
--
-- Сервер вызывает процедуры (CALL sp_…) вместо своих цепочек SQL; права ролей приложения
-- по-прежнему проверяет сервер. Ошибки процедур — собственные коды SQLSTATE:
--   TS400 — неверные данные, TS404 — не найдено, TS409 — конфликт; в HINT — машинный код для приложения.
--
-- Контекст операции (кто, что за операция, причина, куда) передаётся в триггеры через
-- set_config(…, true) — переменные живут только до конца транзакции (fn_ts_context).
--
-- Событие: fn_close_expired_discounts(). Расширения pg_cron на сервере БД нет
-- (pg_available_extensions пуст), поэтому ежедневный запуск делает сервер приложения:
-- ru.tehnosklad.server.common.DbEvents — @Scheduled каждый день в 00:05 и при старте сервера.
-- =====================================================================
SET search_path TO project;

-- ===================================================================== а) домены
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                   WHERE n.nspname = 'project' AND t.typname = 'money_type') THEN
        CREATE DOMAIN money_type AS NUMERIC(12,2) CHECK (VALUE >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                   WHERE n.nspname = 'project' AND t.typname = 'percent_type') THEN
        CREATE DOMAIN percent_type AS NUMERIC(5,2) CHECK (VALUE >= 0 AND VALUE <= 100);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                   WHERE n.nspname = 'project' AND t.typname = 'article_type') THEN
        -- буквы (в том числе кириллица), цифры, пробел, точка, косая черта, подчёркивание, дефис; без пробелов по краям
        CREATE DOMAIN article_type AS VARCHAR(50) CHECK (VALUE ~ '^[[:alnum:] ./_-]+$' AND VALUE = btrim(VALUE));
    END IF;
END $$;
COMMENT ON DOMAIN money_type   IS 'Денежная сумма в рублях: две цифры после запятой, не меньше нуля';
COMMENT ON DOMAIN percent_type IS 'Процент от 0 до 100';
COMMENT ON DOMAIN article_type IS 'Артикул модели: буквы, цифры, пробел и . / _ -';
-- phone_type не создаётся: телефонов в схеме нет.

-- представления зависят от колонок, тип которых меняется, — пересоздаются ниже
DROP VIEW IF EXISTS v_stock;
DROP VIEW IF EXISTS v_current_price;
DROP VIEW IF EXISTS v_active_discount;

-- применение доменов к колонкам; данные сохраняются (тип совпадает по сути, добавляется только проверка)
DO $$
DECLARE c record;
BEGIN
    FOR c IN SELECT * FROM (VALUES
            ('prices', 'price_rub', 'money_type'),
            ('sales', 'price_rub', 'money_type'),
            ('discounts', 'percent', 'percent_type'),
            ('sales', 'discount_pct', 'percent_type'),
            ('models', 'article', 'article_type'),
            ('sales', 'article', 'article_type'),
            ('stock_operations', 'article', 'article_type')) AS x(tbl, col, dom)
    LOOP
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_schema = 'project' AND table_name = c.tbl AND column_name = c.col AND domain_name = c.dom) THEN
            IF c.tbl = 'sales' AND c.col = 'price_rub' THEN
                -- вычисляемая сумма продажи зависит от цены: снимается и считается заново (значения те же)
                ALTER TABLE sales DROP COLUMN total_rub;
                ALTER TABLE sales ALTER COLUMN price_rub TYPE money_type;
                ALTER TABLE sales ADD COLUMN total_rub NUMERIC(14,2) GENERATED ALWAYS AS (price_rub * quantity) STORED;
            ELSE
                EXECUTE format('ALTER TABLE %I ALTER COLUMN %I TYPE %I', c.tbl, c.col, c.dom);
            END IF;
        END IF;
    END LOOP;
END $$;

-- ===================================================================== контекст операции для триггеров
CREATE OR REPLACE FUNCTION fn_ts_context(p_user_id INTEGER, p_ip TEXT DEFAULT NULL, p_op TEXT DEFAULT NULL,
                                         p_reason TEXT DEFAULT NULL, p_to_location INTEGER DEFAULT NULL)
RETURNS VOID LANGUAGE plpgsql SET search_path = project, pg_catalog AS $$
BEGIN
    PERFORM set_config('ts.user_id', COALESCE(p_user_id::TEXT, ''), true);
    IF p_ip IS NOT NULL THEN PERFORM set_config('ts.ip', p_ip, true); END IF;
    PERFORM set_config('ts.op', COALESCE(p_op, ''), true);
    PERFORM set_config('ts.reason', COALESCE(p_reason, ''), true);
    PERFORM set_config('ts.to_location', COALESCE(p_to_location::TEXT, ''), true);
END $$;
COMMENT ON FUNCTION fn_ts_context IS 'Кто и какую операцию выполняет в текущей транзакции — для журналов в триггерах';

-- ===================================================================== б) функции
CREATE OR REPLACE FUNCTION fn_price_in_currency(p_model_id INTEGER, p_currency CHAR(3))
RETURNS NUMERIC(12,2) LANGUAGE sql STABLE SET search_path = project, pg_catalog AS $$
    SELECT ROUND(p.price_rub / c.rate_rub, 2)::NUMERIC(12,2)
    FROM (SELECT price_rub FROM prices WHERE model_id = p_model_id ORDER BY set_at DESC, id DESC LIMIT 1) p
    CROSS JOIN (SELECT rate_rub FROM currencies WHERE code = p_currency) c
$$;
COMMENT ON FUNCTION fn_price_in_currency IS 'Текущая цена модели в валюте по курсу из справочника (ТЗ 5.4.4)';

-- актуальная цена: последняя по дате установки; цена в валюте — через fn_price_in_currency
CREATE VIEW v_current_price AS
SELECT DISTINCT ON (p.model_id) p.model_id, p.price_rub,
       fn_price_in_currency(p.model_id, c.code) AS price_currency, c.code AS currency
FROM prices p JOIN currencies c ON c.id = p.currency_id
ORDER BY p.model_id, p.set_at DESC, p.id DESC;

CREATE VIEW v_active_discount AS
SELECT DISTINCT ON (d.model_id) d.model_id, d.percent, r.name AS reason, d.date_start, d.date_end
FROM discounts d JOIN discount_reasons r ON r.id = d.reason_id
WHERE d.date_start <= CURRENT_DATE AND (d.date_end IS NULL OR d.date_end >= CURRENT_DATE)
ORDER BY d.model_id, d.date_start DESC, d.id DESC;

CREATE VIEW v_stock AS
SELECT sp.id AS position_id, m.id AS model_id, m.article, pr.name AS product, c.name AS category,
       mf.name AS manufacturer, co.name AS country, b.id AS batch_id, b.batch_number, b.manufacture_date,
       b.warranty_months, l.id AS location_id, l.name AS location, lt.name AS location_type,
       sp.arrival_date, sp.quantity, cp.price_rub, COALESCE(ad.percent, 0) AS discount_pct,
       ROUND(cp.price_rub * (1 - COALESCE(ad.percent, 0) / 100), 2) AS price_final,
       ROUND(sp.quantity * cp.price_rub * (1 - COALESCE(ad.percent, 0) / 100), 2) AS total_rub,
       (CURRENT_DATE - sp.arrival_date) AS days_in_stock
FROM stock_positions sp
JOIN batches b          ON b.id = sp.batch_id
JOIN models m           ON m.id = b.model_id
JOIN products pr        ON pr.id = m.product_id
JOIN categories c       ON c.id = pr.category_id
JOIN manufacturers mf   ON mf.id = m.manufacturer_id
JOIN countries co       ON co.id = mf.country_id
JOIN locations l        ON l.id = sp.location_id
JOIN location_types lt  ON lt.id = l.type_id
LEFT JOIN v_current_price cp ON cp.model_id = m.id
LEFT JOIN v_active_discount ad ON ad.model_id = m.id;

-- «Более N лет» — строго больше N календарных лет: пролежавшая ровно год партия в «более 1 года» не попадает,
-- со следующего дня — попадает. «Более 1 года» не включает «более 2 лет». Только склады, только остаток > 0.
CREATE OR REPLACE FUNCTION fn_aged_stock(p_years INTEGER)
RETURNS TABLE (position_id INTEGER, article VARCHAR, product VARCHAR, category VARCHAR, location VARCHAR,
               arrival_date DATE, days_in_stock INTEGER, quantity INTEGER, total_rub NUMERIC)
LANGUAGE sql STABLE SET search_path = project, pg_catalog AS $$
    SELECT v.position_id, v.article::VARCHAR, v.product, v.category, v.location, v.arrival_date, v.days_in_stock,
           v.quantity, v.total_rub
    FROM v_stock v
    WHERE v.location_type = 'склад' AND v.quantity > 0
      AND v.arrival_date < CURRENT_DATE - make_interval(years => p_years)
      AND (p_years >= 2 OR v.arrival_date >= CURRENT_DATE - make_interval(years => 2))
    ORDER BY v.arrival_date
$$;
COMMENT ON FUNCTION fn_aged_stock IS 'Отчёт: товар на складе строго больше N календарных лет (ТЗ 5.8.2)';

CREATE OR REPLACE FUNCTION fn_stock_by_category()
RETURNS TABLE (category VARCHAR, models INTEGER, warehouse_qty INTEGER, shop_qty INTEGER, total_rub NUMERIC)
LANGUAGE sql STABLE SET search_path = project, pg_catalog AS $$
    SELECT c.name, count(DISTINCT v.model_id)::INTEGER,
           COALESCE(sum(v.quantity) FILTER (WHERE v.location_type = 'склад'), 0)::INTEGER,
           COALESCE(sum(v.quantity) FILTER (WHERE v.location_type = 'магазин'), 0)::INTEGER,
           COALESCE(sum(v.total_rub), 0)
    FROM categories c LEFT JOIN v_stock v ON v.category = c.name AND v.quantity > 0
    GROUP BY c.id, c.name ORDER BY c.id
$$;
COMMENT ON FUNCTION fn_stock_by_category IS 'Отчёт: остатки и суммы по функциональному назначению, склад и магазин отдельно';

-- продажи за последние p_days дней (1 — только сегодня), новые сверху; p_seller_id — только продажи этого продавца
CREATE OR REPLACE FUNCTION fn_sales_report(p_days INTEGER, p_seller_id INTEGER DEFAULT NULL)
RETURNS TABLE (id INTEGER, model_id INTEGER, article VARCHAR, product VARCHAR, location VARCHAR, quantity INTEGER,
               price_rub NUMERIC, discount_pct NUMERIC, total_rub NUMERIC, seller VARCHAR, sold_at TIMESTAMPTZ,
               canceled BOOLEAN, seller_id INTEGER)
LANGUAGE sql STABLE SET search_path = project, pg_catalog AS $$
    SELECT s.id, s.model_id, s.article::VARCHAR, s.product, l.name, s.quantity, s.price_rub, s.discount_pct, s.total_rub,
           u.full_name, s.sold_at, s.canceled_at IS NOT NULL, s.seller_id
    FROM sales s JOIN locations l ON l.id = s.location_id LEFT JOIN app_users u ON u.id = s.seller_id
    WHERE s.sold_at >= (CURRENT_DATE - (p_days - 1))::TIMESTAMPTZ
      AND (p_seller_id IS NULL OR s.seller_id = p_seller_id)
    ORDER BY s.sold_at DESC LIMIT 500
$$;
COMMENT ON FUNCTION fn_sales_report IS 'Отчёт о продажах за N дней (все или одного продавца)';

CREATE OR REPLACE FUNCTION fn_sales_summary(p_days INTEGER, p_seller_id INTEGER DEFAULT NULL)
RETURNS TABLE (sales_count INTEGER, units INTEGER, revenue NUMERIC, canceled_count INTEGER)
LANGUAGE sql STABLE SET search_path = project, pg_catalog AS $$
    SELECT count(*) FILTER (WHERE canceled_at IS NULL)::INTEGER,
           COALESCE(sum(quantity) FILTER (WHERE canceled_at IS NULL), 0)::INTEGER,
           COALESCE(sum(total_rub) FILTER (WHERE canceled_at IS NULL), 0),
           count(*) FILTER (WHERE canceled_at IS NOT NULL)::INTEGER
    FROM sales
    WHERE sold_at >= (CURRENT_DATE - (p_days - 1))::TIMESTAMPTZ
      AND (p_seller_id IS NULL OR seller_id = p_seller_id)
$$;
COMMENT ON FUNCTION fn_sales_summary IS 'Итоги продаж за N дней: число продаж, штук, выручка, отмены';

-- ===================================================================== в) процедуры
CREATE OR REPLACE PROCEDURE sp_sell(p_position_id INTEGER, p_quantity INTEGER, p_user_id INTEGER, INOUT p_sale_id INTEGER DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE r RECORD; v_price NUMERIC; v_disc NUMERIC; v_unit NUMERIC;
BEGIN
    IF p_quantity IS NULL OR p_quantity < 1 OR p_quantity > 999 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Количество — от 1 до 999', HINT = 'VALIDATION';
    END IF;
    -- позиция блокируется: два продавца не продадут последнюю штуку дважды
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
    v_unit := ROUND(v_price * (1 - v_disc / 100), 2);   -- цена, скидка и артикул фиксируются на момент продажи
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
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_sell IS 'Продажа: остаток уменьшается, цена со скидкой и артикул запоминаются в продаже';

-- права на отмену (своя продажа продавца за 30 минут или любая — менеджер, руководитель, админ) проверяет сервер
CREATE OR REPLACE PROCEDURE sp_cancel_sale(p_sale_id INTEGER, p_user_id INTEGER)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE s RECORD; v_pos INTEGER;
BEGIN
    SELECT * INTO s FROM sales WHERE id = p_sale_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Продажа не найдена', HINT = 'NOT_FOUND';
    END IF;
    IF s.canceled_at IS NOT NULL THEN
        RAISE EXCEPTION USING ERRCODE = 'TS409', MESSAGE = 'Продажа уже отменена', HINT = 'ALREADY_CANCELED';
    END IF;
    IF s.batch_id IS NULL THEN
        RAISE EXCEPTION USING ERRCODE = 'TS409', MESSAGE = 'Товар удалён — вернуть его на склад нельзя', HINT = 'PRODUCT_DELETED';
    END IF;

    PERFORM fn_ts_context(p_user_id, NULL, 'RETURN', 'Отмена продажи №' || p_sale_id);
    SELECT id INTO v_pos FROM stock_positions
    WHERE batch_id = s.batch_id AND location_id = s.location_id AND arrival_date = s.arrival_date FOR UPDATE;
    IF v_pos IS NULL THEN
        INSERT INTO stock_positions(batch_id, location_id, arrival_date, quantity) VALUES (s.batch_id, s.location_id, s.arrival_date, s.quantity);
    ELSE
        UPDATE stock_positions SET quantity = quantity + s.quantity WHERE id = v_pos;
    END IF;
    UPDATE sales SET canceled_at = now(), canceled_by = p_user_id WHERE id = p_sale_id;
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_cancel_sale IS 'Отмена продажи (возврат): товар возвращается на то же место, продажа помечается отменённой';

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
    PERFORM 1 FROM models WHERE id = p_model_id FOR UPDATE;   -- номер партии считается по числу партий модели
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

    -- дата изготовления и гарантия — как у последней партии модели, если не указаны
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
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_receive IS 'Приёмка на склад: новая партия и позиция хранения с сегодняшней датой поступления';

CREATE OR REPLACE PROCEDURE sp_write_off(p_position_id INTEGER, p_quantity INTEGER, p_reason VARCHAR, p_user_id INTEGER,
                                         INOUT p_model_id INTEGER DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE v_qty INTEGER;
BEGIN
    IF p_reason IS NULL OR btrim(p_reason) = '' THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Укажите причину', HINT = 'VALIDATION';
    END IF;
    IF p_quantity IS NULL OR p_quantity < 1 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Больше нуля', HINT = 'VALIDATION';
    END IF;
    SELECT b.model_id, sp.quantity INTO p_model_id, v_qty
    FROM stock_positions sp JOIN batches b ON b.id = sp.batch_id WHERE sp.id = p_position_id FOR UPDATE OF sp;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Позиция хранения не найдена', HINT = 'NOT_FOUND';
    END IF;
    IF p_quantity > v_qty THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = format('Можно списать не больше %s шт.', v_qty), HINT = 'NOT_ENOUGH';
    END IF;
    PERFORM fn_ts_context(p_user_id, NULL, 'WRITE_OFF', p_reason);
    IF p_quantity = v_qty THEN DELETE FROM stock_positions WHERE id = p_position_id;   -- пустая позиция удаляется
    ELSE UPDATE stock_positions SET quantity = quantity - p_quantity WHERE id = p_position_id;
    END IF;
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_write_off IS 'Списание с причиной (брак, повреждение, недостача, возврат поставщику)';

CREATE OR REPLACE PROCEDURE sp_adjust(p_position_id INTEGER, p_actual_quantity INTEGER, p_user_id INTEGER,
                                      INOUT p_model_id INTEGER DEFAULT NULL, INOUT p_old_quantity INTEGER DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
BEGIN
    IF p_actual_quantity IS NULL OR p_actual_quantity < 0 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Не меньше нуля', HINT = 'VALIDATION';
    END IF;
    SELECT b.model_id, sp.quantity INTO p_model_id, p_old_quantity
    FROM stock_positions sp JOIN batches b ON b.id = sp.batch_id WHERE sp.id = p_position_id FOR UPDATE OF sp;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Позиция хранения не найдена', HINT = 'NOT_FOUND';
    END IF;
    IF p_actual_quantity = p_old_quantity THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Остаток совпадает с учётом', HINT = 'NO_CHANGE';
    END IF;
    PERFORM fn_ts_context(p_user_id, NULL, 'ADJUST', format('Инвентаризация: было %s, стало %s', p_old_quantity, p_actual_quantity));
    IF p_actual_quantity = 0 THEN DELETE FROM stock_positions WHERE id = p_position_id;
    ELSE UPDATE stock_positions SET quantity = p_actual_quantity WHERE id = p_position_id;
    END IF;
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_adjust IS 'Инвентаризация: фактический остаток вместо учётного, разница — в журнал';

CREATE OR REPLACE PROCEDURE sp_move(p_position_id INTEGER, p_to_location_id INTEGER, p_quantity INTEGER, p_user_id INTEGER,
                                    INOUT p_model_id INTEGER DEFAULT NULL)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE src RECORD; v_to_type VARCHAR; v_date DATE; v_dst INTEGER;
BEGIN
    IF p_quantity IS NULL OR p_quantity < 1 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Больше нуля', HINT = 'VALIDATION';
    END IF;
    SELECT sp.id, sp.batch_id, b.model_id, sp.location_id, sp.arrival_date, sp.quantity INTO src
    FROM stock_positions sp JOIN batches b ON b.id = sp.batch_id WHERE sp.id = p_position_id FOR UPDATE OF sp;
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'TS404', MESSAGE = 'Позиция хранения не найдена', HINT = 'NOT_FOUND';
    END IF;
    SELECT t.name INTO v_to_type FROM locations l JOIN location_types t ON t.id = l.type_id WHERE l.id = p_to_location_id;
    IF v_to_type IS NULL THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Неизвестное место хранения', HINT = 'UNKNOWN_LOCATION';
    END IF;
    IF src.location_id = p_to_location_id THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Выберите другое место хранения', HINT = 'SAME_LOCATION';
    END IF;
    IF p_quantity > src.quantity THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = format('Можно переместить не больше %s шт.', src.quantity), HINT = 'NOT_ENOUGH';
    END IF;
    p_model_id := src.model_id;

    -- в зале дата поступления — сегодня; между складами сохраняется, чтобы срок хранения не обнулялся
    v_date := CASE WHEN v_to_type = 'магазин' THEN CURRENT_DATE ELSE src.arrival_date END;
    PERFORM fn_ts_context(p_user_id, NULL, 'MOVE', NULL, p_to_location_id);
    SELECT id INTO v_dst FROM stock_positions
    WHERE batch_id = src.batch_id AND location_id = p_to_location_id AND arrival_date = v_date FOR UPDATE;
    IF v_dst IS NULL THEN
        INSERT INTO stock_positions(batch_id, location_id, arrival_date, quantity) VALUES (src.batch_id, p_to_location_id, v_date, p_quantity);
    ELSE
        UPDATE stock_positions SET quantity = quantity + p_quantity WHERE id = v_dst;
    END IF;
    IF p_quantity = src.quantity THEN DELETE FROM stock_positions WHERE id = src.id;
    ELSE UPDATE stock_positions SET quantity = quantity - p_quantity WHERE id = src.id;
    END IF;
    PERFORM fn_ts_context(p_user_id);   -- вид операции не переходит на следующие изменения в транзакции
END $$;
COMMENT ON PROCEDURE sp_move IS 'Перемещение между складом и торговым залом';

-- ===================================================================== г) триггеры
-- 1. запрет отрицательного остатка (понятная ошибка раньше, чем сработает CHECK)
CREATE OR REPLACE FUNCTION trg_stock_not_negative() RETURNS TRIGGER
LANGUAGE plpgsql SET search_path = project, pg_catalog AS $$
BEGIN
    IF NEW.quantity < 0 THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Остаток не может быть отрицательным', HINT = 'NOT_ENOUGH';
    END IF;
    RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS stock_not_negative ON stock_positions;
CREATE TRIGGER stock_not_negative BEFORE INSERT OR UPDATE OF quantity ON stock_positions
    FOR EACH ROW EXECUTE FUNCTION trg_stock_not_negative();

-- 2. журнал движения: каждое изменение остатка — ровно одна строка в stock_operations.
--    Вид операции и автора задаёт процедура (fn_ts_context); изменение в обход приложения пишется как ADJUST.
--    При перемещении пишется только уход с места-источника (куда — из контекста), приход — часть той же операции.
--    Удаление позиций каскадом (удалили товар) не журналируется — как и раньше.
CREATE OR REPLACE FUNCTION trg_stock_journal() RETURNS TRIGGER
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE
    v_op     TEXT    := NULLIF(current_setting('ts.op', true), '');
    v_user   INTEGER := NULLIF(current_setting('ts.user_id', true), '')::INTEGER;
    v_reason TEXT    := NULLIF(current_setting('ts.reason', true), '');
    v_to     INTEGER := NULLIF(current_setting('ts.to_location', true), '')::INTEGER;
    v_old INTEGER := 0; v_new INTEGER := 0; v_delta INTEGER;
    v_batch INTEGER; v_loc INTEGER; v_from_loc INTEGER; v_dest INTEGER; v_qty INTEGER;
BEGIN
    IF pg_trigger_depth() > 1 THEN RETURN NULL; END IF;
    IF TG_OP IN ('UPDATE', 'DELETE') THEN v_old := OLD.quantity; v_batch := OLD.batch_id; v_loc := OLD.location_id; END IF;
    IF TG_OP IN ('UPDATE', 'INSERT') THEN v_new := NEW.quantity; v_batch := NEW.batch_id; v_loc := NEW.location_id; END IF;
    v_delta := v_new - v_old;
    IF v_delta = 0 THEN RETURN NULL; END IF;

    IF v_op IS NULL OR (v_op IN ('SALE', 'WRITE_OFF') AND v_delta > 0) OR (v_op IN ('RECEIPT', 'RETURN') AND v_delta < 0) THEN
        v_op := 'ADJUST';
        v_reason := format('Изменение в обход приложения: было %s, стало %s', v_old, v_new);
    END IF;
    IF v_op = 'MOVE' THEN
        IF v_delta > 0 THEN RETURN NULL; END IF;
        v_from_loc := v_loc; v_dest := v_to; v_qty := -v_delta;
    ELSIF v_op IN ('SALE', 'WRITE_OFF') THEN v_from_loc := v_loc; v_qty := -v_delta;
    ELSIF v_op IN ('RECEIPT', 'RETURN') THEN v_dest := v_loc; v_qty := v_delta;
    ELSE v_from_loc := v_loc; v_dest := v_loc; v_qty := v_delta;
    END IF;

    INSERT INTO stock_operations(op, model_id, article, product, from_location_id, to_location_id, quantity, reason, user_id)
    SELECT v_op, m.id, m.article, p.name, v_from_loc, v_dest, v_qty, v_reason, v_user
    FROM batches b JOIN models m ON m.id = b.model_id JOIN products p ON p.id = m.product_id WHERE b.id = v_batch;
    RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS stock_journal ON stock_positions;
CREATE TRIGGER stock_journal AFTER INSERT OR UPDATE OF quantity OR DELETE ON stock_positions
    FOR EACH ROW EXECUTE FUNCTION trg_stock_journal();

-- 3. журнал действий для цен, скидок, курсов валют и сотрудников; кто и с какого адреса — из fn_ts_context
CREATE OR REPLACE FUNCTION trg_audit() RETURNS TRIGGER
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE
    v_user INTEGER := NULLIF(current_setting('ts.user_id', true), '')::INTEGER;
    v_ip   TEXT    := NULLIF(current_setting('ts.ip', true), '');
    v_action TEXT; v_details TEXT; v_art TEXT;
BEGIN
    IF pg_trigger_depth() > 1 THEN RETURN NULL; END IF;   -- каскадное удаление вместе с товаром
    CASE TG_TABLE_NAME
    WHEN 'prices' THEN
        SELECT article INTO v_art FROM models WHERE id = NEW.model_id;
        v_action := 'PRICE_SET'; v_details := v_art || ': ' || NEW.price_rub || ' ₽';
    WHEN 'discounts' THEN
        SELECT article INTO v_art FROM models WHERE id = COALESCE(NEW.model_id, OLD.model_id);
        IF TG_OP = 'INSERT' THEN
            v_action := 'DISCOUNT_SET';
            v_details := v_art || ': ' || NEW.percent || '% с ' || to_char(NEW.date_start, 'DD.MM.YYYY')
                         || COALESCE(' по ' || to_char(NEW.date_end, 'DD.MM.YYYY'), '');
        ELSIF TG_OP = 'UPDATE' THEN
            IF NEW.date_end IS NOT DISTINCT FROM OLD.date_end THEN RETURN NULL; END IF;
            v_action := 'DISCOUNT_REMOVE';
            v_details := v_art || ': ' || NEW.percent || '% действует по ' || COALESCE(to_char(NEW.date_end, 'DD.MM.YYYY'), 'без срока');
        ELSE
            v_action := 'DISCOUNT_REMOVE';
            v_details := v_art || ': отменена ' || OLD.percent || '% с ' || to_char(OLD.date_start, 'DD.MM.YYYY');
        END IF;
    WHEN 'currencies' THEN
        IF NEW.rate_rub IS NOT DISTINCT FROM OLD.rate_rub THEN RETURN NULL; END IF;
        v_action := 'CURRENCY_RATE'; v_details := NEW.code || ' = ' || NEW.rate_rub || ' ₽';
    WHEN 'app_users' THEN
        IF TG_OP = 'INSERT' THEN v_action := 'USER_CREATE'; v_details := NEW.login || ' ' || NEW.role;
        ELSIF TG_OP = 'DELETE' THEN v_action := 'USER_DELETE'; v_details := OLD.login;
        ELSIF NEW.role IS DISTINCT FROM OLD.role THEN v_action := 'USER_ROLE'; v_details := NEW.login || ' → ' || NEW.role;
        ELSIF NEW.active IS DISTINCT FROM OLD.active THEN
            v_action := CASE WHEN NEW.active THEN 'USER_UNBLOCK' ELSE 'USER_BLOCK' END; v_details := NEW.login;
        ELSE RETURN NULL;   -- вход, неудачные попытки, пароль — пишет сервер
        END IF;
    END CASE;
    INSERT INTO audit_log(user_id, action, details, ip) VALUES (v_user, v_action, left(v_details, 500), v_ip);
    RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS audit_prices ON prices;
CREATE TRIGGER audit_prices AFTER INSERT ON prices FOR EACH ROW EXECUTE FUNCTION trg_audit();
DROP TRIGGER IF EXISTS audit_discounts ON discounts;
CREATE TRIGGER audit_discounts AFTER INSERT OR UPDATE OR DELETE ON discounts FOR EACH ROW EXECUTE FUNCTION trg_audit();
DROP TRIGGER IF EXISTS audit_currencies ON currencies;
CREATE TRIGGER audit_currencies AFTER UPDATE OF rate_rub ON currencies FOR EACH ROW EXECUTE FUNCTION trg_audit();
DROP TRIGGER IF EXISTS audit_users ON app_users;
CREATE TRIGGER audit_users AFTER INSERT OR UPDATE OF role, active OR DELETE ON app_users FOR EACH ROW EXECUTE FUNCTION trg_audit();

-- 4. даты скидки: начало не позже конца
CREATE OR REPLACE FUNCTION trg_discount_dates() RETURNS TRIGGER
LANGUAGE plpgsql SET search_path = project, pg_catalog AS $$
BEGIN
    IF NEW.date_end IS NOT NULL AND NEW.date_end < NEW.date_start THEN
        RAISE EXCEPTION USING ERRCODE = 'TS400', MESSAGE = 'Скидка заканчивается раньше, чем начинается', HINT = 'DATE_TO';
    END IF;
    RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS discount_dates ON discounts;
CREATE TRIGGER discount_dates BEFORE INSERT OR UPDATE OF date_start, date_end ON discounts
    FOR EACH ROW EXECUTE FUNCTION trg_discount_dates();

-- 5. дата изменения: курс валюты (updated_on) и фото модели (updated_at)
CREATE OR REPLACE FUNCTION trg_touch_updated() RETURNS TRIGGER
LANGUAGE plpgsql SET search_path = project, pg_catalog AS $$
BEGIN
    IF TG_TABLE_NAME = 'currencies' THEN
        -- явно заданную дату (восстановление после теста) не трогаем
        IF NEW.rate_rub IS DISTINCT FROM OLD.rate_rub AND NEW.updated_on IS NOT DISTINCT FROM OLD.updated_on THEN
            NEW.updated_on := CURRENT_DATE;
        END IF;
    ELSE
        NEW.updated_at := now();
    END IF;
    RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS touch_currencies ON currencies;
CREATE TRIGGER touch_currencies BEFORE UPDATE ON currencies FOR EACH ROW EXECUTE FUNCTION trg_touch_updated();
DROP TRIGGER IF EXISTS touch_model_photos ON model_photos;
CREATE TRIGGER touch_model_photos BEFORE UPDATE ON model_photos FOR EACH ROW EXECUTE FUNCTION trg_touch_updated();

-- ===================================================================== д) событие
ALTER TABLE discounts ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;
COMMENT ON COLUMN discounts.closed_at IS 'Когда ежедневное событие закрыло истёкшую скидку';

CREATE OR REPLACE FUNCTION fn_close_expired_discounts() RETURNS INTEGER
LANGUAGE plpgsql SECURITY DEFINER SET search_path = project, pg_catalog AS $$
DECLARE v_n INTEGER; v_list TEXT;
BEGIN
    WITH closed AS (
        UPDATE discounts d SET closed_at = now()
        WHERE d.date_end < CURRENT_DATE AND d.closed_at IS NULL
        RETURNING d.model_id, d.percent, d.date_end)
    SELECT count(*), string_agg(COALESCE(m.article, '—') || ' ' || c.percent || '% по ' || to_char(c.date_end, 'DD.MM.YYYY'), ', ')
    INTO v_n, v_list
    FROM closed c LEFT JOIN models m ON m.id = c.model_id;
    IF v_n > 0 THEN
        INSERT INTO audit_log(user_id, action, details) VALUES (NULL, 'DISCOUNTS_EXPIRED', left('Закрыто ' || v_n || ': ' || v_list, 500));
    END IF;
    RETURN v_n;
END $$;
COMMENT ON FUNCTION fn_close_expired_discounts IS
    'Событие (ежедневно): закрывает скидки с истёкшим сроком и пишет итог в журнал действий. Запуск — сервер, DbEvents (pg_cron недоступен)';

-- ===================================================================== ж) индексы
CREATE INDEX IF NOT EXISTS ix_sales_seller_sold   ON sales (seller_id, sold_at DESC);            -- fn_sales_report продавца
CREATE INDEX IF NOT EXISTS ix_positions_place     ON stock_positions (batch_id, location_id, arrival_date);  -- возврат и перемещение
CREATE INDEX IF NOT EXISTS ix_discounts_open_end  ON discounts (date_end) WHERE closed_at IS NULL;  -- событие

-- процедуры с правами владельца (SECURITY DEFINER) не должны быть доступны всем подряд;
-- кому что можно — 08_roles.sql
REVOKE EXECUTE ON FUNCTION fn_close_expired_discounts() FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_sell(INTEGER, INTEGER, INTEGER, INTEGER) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_cancel_sale(INTEGER, INTEGER) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_receive(INTEGER, INTEGER, INTEGER, DATE, INTEGER, VARCHAR) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_write_off(INTEGER, INTEGER, VARCHAR, INTEGER, INTEGER) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_adjust(INTEGER, INTEGER, INTEGER, INTEGER, INTEGER) FROM PUBLIC;
REVOKE EXECUTE ON PROCEDURE sp_move(INTEGER, INTEGER, INTEGER, INTEGER, INTEGER) FROM PUBLIC;
