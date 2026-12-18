-- =====================================================================
-- ТехноСклад: продажи (схема project)
-- Продажа уменьшает остаток позиции хранения. Цена и скидка запоминаются на момент продажи,
-- артикул и наименование — тоже: история продаж сохраняется, даже если модель потом удалят.
-- Отменённая продажа не удаляется, а помечается (canceled_at), товар возвращается на место.
-- =====================================================================
SET search_path TO project;

CREATE TABLE IF NOT EXISTS sales (
    id           SERIAL PRIMARY KEY,
    model_id     INTEGER       REFERENCES models (id) ON DELETE SET NULL,
    batch_id     INTEGER       REFERENCES batches (id) ON DELETE SET NULL,
    location_id  INTEGER       NOT NULL REFERENCES locations (id) ON DELETE RESTRICT,
    arrival_date DATE          NOT NULL,
    article      VARCHAR(50)   NOT NULL,
    product      VARCHAR(150)  NOT NULL,
    quantity     INTEGER       NOT NULL CHECK (quantity BETWEEN 1 AND 999),
    price_rub    NUMERIC(12,2) NOT NULL CHECK (price_rub > 0),
    discount_pct NUMERIC(5,2)  NOT NULL DEFAULT 0 CHECK (discount_pct >= 0 AND discount_pct < 100),
    total_rub    NUMERIC(14,2) GENERATED ALWAYS AS (price_rub * quantity) STORED,
    seller_id    INTEGER       REFERENCES app_users (id) ON DELETE SET NULL,
    sold_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    canceled_at  TIMESTAMPTZ,
    canceled_by  INTEGER       REFERENCES app_users (id) ON DELETE SET NULL,
    CHECK (canceled_at IS NULL OR canceled_at >= sold_at)
);

CREATE INDEX IF NOT EXISTS sales_sold_at ON sales (sold_at DESC);
COMMENT ON TABLE sales IS 'Продажи';
