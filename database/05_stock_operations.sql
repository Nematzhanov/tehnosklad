-- =====================================================================
-- ТехноСклад: журнал движения товара (схема project)
-- Каждое изменение остатков записывается сюда: приёмка, перемещение, продажа, возврат,
-- списание и инвентаризация. Артикул и наименование сохраняются, чтобы история
-- не терялась при удалении модели. Для инвентаризации quantity — разница (может быть < 0).
-- =====================================================================
SET search_path TO project;

CREATE TABLE IF NOT EXISTS stock_operations (
    id               SERIAL PRIMARY KEY,
    op               VARCHAR(12)  NOT NULL CHECK (op IN ('RECEIPT', 'MOVE', 'SALE', 'RETURN', 'WRITE_OFF', 'ADJUST')),
    model_id         INTEGER      REFERENCES models (id) ON DELETE SET NULL,
    article          VARCHAR(50)  NOT NULL,
    product          VARCHAR(150) NOT NULL,
    from_location_id INTEGER      REFERENCES locations (id) ON DELETE SET NULL,
    to_location_id   INTEGER      REFERENCES locations (id) ON DELETE SET NULL,
    quantity         INTEGER      NOT NULL CHECK (quantity <> 0 AND quantity BETWEEN -99999 AND 99999),
    reason           VARCHAR(100),
    user_id          INTEGER      REFERENCES app_users (id) ON DELETE SET NULL,
    at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (op = 'ADJUST' OR quantity > 0)
);

CREATE INDEX IF NOT EXISTS stock_operations_at ON stock_operations (at DESC);
COMMENT ON TABLE stock_operations IS 'Журнал движения товара';
