-- =====================================================================
-- ТехноСклад: роли СУБД и права (схема project) — по матрице docs/roles.md
--
-- ВЫПОЛНЯЕТ АДМИНИСТРАТОР СУБД. Для CREATE ROLE нужно право CREATEROLE, а у учётной записи
-- проекта его нет (pg_roles.rolcreaterole = false), поэтому скрипт вынесен отдельно от 07_db_logic.sql.
-- Запуск: psql -v ON_ERROR_STOP=1 -1 -f db/08_roles.sql  (можно повторно).
--
-- Роли групповые (NOLOGIN): сотруднику выдаётся своя учётная запись СУБД и одна из ролей:
--   GRANT ts_keeper TO <учётная запись>;
-- Складские операции и продажи выполняются только процедурами (SECURITY DEFINER): ролям не нужны права
-- на прямую запись в остатки и журналы — менять остатки в обход процедур они не могут.
-- Ограничения внутри строк (продавец видит и отменяет только свои продажи, отмена за 30 минут)
-- проверяет сервер приложения.
-- =====================================================================
SET search_path TO project;

-- ---------------------------------------------------------------- роли
DO $$
DECLARE r TEXT;
BEGIN
    FOREACH r IN ARRAY ARRAY['ts_seller', 'ts_keeper', 'ts_manager', 'ts_head', 'ts_admin'] LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
            EXECUTE format('CREATE ROLE %I NOLOGIN', r);
        END IF;
    END LOOP;
END $$;
COMMENT ON ROLE ts_seller  IS 'ТехноСклад: продавец — продажи в торговом зале';
COMMENT ON ROLE ts_keeper  IS 'ТехноСклад: кладовщик — приёмка, перемещение, списание, инвентаризация';
COMMENT ON ROLE ts_manager IS 'ТехноСклад: менеджер магазина — ассортимент, цены, скидки, возвраты';
COMMENT ON ROLE ts_head    IS 'ТехноСклад: руководитель — отчёты, журналы, скидки, возвраты';
COMMENT ON ROLE ts_admin   IS 'ТехноСклад: администратор — всё, включая сотрудников и удаление товаров';
-- ---------------------------------------------------------------- конец создания ролей

-- начинаем с чистого листа: повторный запуск даёт тот же результат
REVOKE ALL ON ALL TABLES IN SCHEMA project FROM ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA project FROM ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA project FROM ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;
REVOKE ALL ON ALL PROCEDURES IN SCHEMA project FROM ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA project FROM PUBLIC;
REVOKE ALL ON ALL PROCEDURES IN SCHEMA project FROM PUBLIC;

GRANT USAGE ON SCHEMA project TO ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;

-- ---------------------------------------------------------------- все: просмотр товаров, цен и наличия
GRANT SELECT ON categories, countries, manufacturers, products, models, parameters, parameter_values, batches,
                location_types, locations, stock_positions, currencies, prices, discount_reasons, discounts,
                model_photos, v_current_price, v_active_discount, v_stock
    TO ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;
GRANT EXECUTE ON FUNCTION fn_price_in_currency(INTEGER, CHAR), fn_ts_context(INTEGER, TEXT, TEXT, TEXT, INTEGER)
    TO ts_seller, ts_keeper, ts_manager, ts_head, ts_admin;

-- ---------------------------------------------------------------- продажи
GRANT EXECUTE ON PROCEDURE sp_sell(INTEGER, INTEGER, INTEGER, INTEGER) TO ts_seller, ts_manager, ts_admin;
GRANT EXECUTE ON PROCEDURE sp_cancel_sale(INTEGER, INTEGER) TO ts_seller, ts_manager, ts_head, ts_admin;
GRANT SELECT ON sales TO ts_seller, ts_manager, ts_head, ts_admin;
GRANT SELECT (id, full_name) ON app_users TO ts_seller, ts_manager, ts_head;   -- имя продавца в отчёте
GRANT EXECUTE ON FUNCTION fn_sales_report(INTEGER, INTEGER), fn_sales_summary(INTEGER, INTEGER)
    TO ts_seller, ts_manager, ts_head, ts_admin;

-- ---------------------------------------------------------------- склад
GRANT EXECUTE ON PROCEDURE sp_receive(INTEGER, INTEGER, INTEGER, DATE, INTEGER, VARCHAR) TO ts_keeper, ts_admin;
GRANT EXECUTE ON PROCEDURE sp_write_off(INTEGER, INTEGER, VARCHAR, INTEGER, INTEGER) TO ts_keeper, ts_admin;
GRANT EXECUTE ON PROCEDURE sp_adjust(INTEGER, INTEGER, INTEGER, INTEGER, INTEGER) TO ts_keeper, ts_admin;
GRANT EXECUTE ON PROCEDURE sp_move(INTEGER, INTEGER, INTEGER, INTEGER, INTEGER) TO ts_keeper, ts_manager, ts_admin;

-- ---------------------------------------------------------------- отчёты и журнал движения
GRANT EXECUTE ON FUNCTION fn_aged_stock(INTEGER), fn_stock_by_category() TO ts_keeper, ts_manager, ts_head, ts_admin;
GRANT SELECT ON stock_operations TO ts_keeper, ts_manager, ts_head, ts_admin;

-- ---------------------------------------------------------------- скидки
GRANT INSERT, UPDATE, DELETE ON discounts TO ts_manager, ts_head, ts_admin;
GRANT USAGE ON SEQUENCE discounts_id_seq TO ts_manager, ts_head, ts_admin;

-- ---------------------------------------------------------------- товары, цены, фото (менеджер; удаление — только администратор)
GRANT INSERT, UPDATE ON products, models, batches, parameters, parameter_values, prices TO ts_manager;
GRANT DELETE ON parameter_values TO ts_manager;
GRANT INSERT ON stock_positions TO ts_manager;                 -- первая партия нового товара
GRANT INSERT, UPDATE, DELETE ON model_photos TO ts_manager;
GRANT USAGE ON SEQUENCE products_id_seq, models_id_seq, batches_id_seq, parameters_id_seq,
                        parameter_values_id_seq, prices_id_seq, stock_positions_id_seq TO ts_manager;

-- ---------------------------------------------------------------- журнал действий
GRANT SELECT ON audit_log TO ts_head, ts_admin;

-- ---------------------------------------------------------------- администратор: всё
GRANT ALL ON ALL TABLES IN SCHEMA project TO ts_admin;
GRANT ALL ON ALL SEQUENCES IN SCHEMA project TO ts_admin;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA project TO ts_admin;
GRANT EXECUTE ON ALL PROCEDURES IN SCHEMA project TO ts_admin;
