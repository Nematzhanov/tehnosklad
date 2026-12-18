-- =====================================================================
-- ТехноСклад: схема базы данных (PostgreSQL), схема project
-- 15 таблиц реляционной модели из отчёта + служебные: пользователи, сеансы, журнал
-- =====================================================================
CREATE SCHEMA IF NOT EXISTS project;
SET search_path TO project;

DROP TABLE IF EXISTS audit_log, sessions, app_users, discounts, discount_reasons, prices, currencies,
    stock_positions, locations, location_types, batches, parameter_values, parameters,
    models, products, manufacturers, countries, categories CASCADE;

-- Категории техники (функциональное назначение)
CREATE TABLE categories (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL UNIQUE,
    description VARCHAR(255)
);
COMMENT ON TABLE categories IS 'Категории техники';

CREATE TABLE countries (
    id   SERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE
);
COMMENT ON TABLE countries IS 'Страны';

CREATE TABLE manufacturers (
    id         SERIAL PRIMARY KEY,
    country_id INTEGER     NOT NULL REFERENCES countries (id) ON DELETE RESTRICT,
    name       VARCHAR(50) NOT NULL UNIQUE
);
COMMENT ON TABLE manufacturers IS 'Изготовители';

-- Товары: обобщённое изделие внутри категории («Холодильник двухкамерный»)
CREATE TABLE products (
    id          SERIAL PRIMARY KEY,
    category_id INTEGER      NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    name        VARCHAR(100) NOT NULL,
    UNIQUE (category_id, name)
);
COMMENT ON TABLE products IS 'Товары';

CREATE TABLE models (
    id              SERIAL PRIMARY KEY,
    product_id      INTEGER     NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    manufacturer_id INTEGER     NOT NULL REFERENCES manufacturers (id) ON DELETE RESTRICT,
    article         VARCHAR(50) NOT NULL,
    name            VARCHAR(50) NOT NULL,
    UNIQUE (manufacturer_id, article)
);
COMMENT ON TABLE models IS 'Модели товаров';

CREATE TABLE parameters (
    id   SERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    unit VARCHAR(15)
);
COMMENT ON TABLE parameters IS 'Технические параметры';

CREATE TABLE parameter_values (
    id           SERIAL PRIMARY KEY,
    model_id     INTEGER     NOT NULL REFERENCES models (id) ON DELETE CASCADE,
    parameter_id INTEGER     NOT NULL REFERENCES parameters (id) ON DELETE RESTRICT,
    value        VARCHAR(50) NOT NULL,
    UNIQUE (model_id, parameter_id)
);
COMMENT ON TABLE parameter_values IS 'Значения технических параметров';

CREATE TABLE batches (
    id               SERIAL PRIMARY KEY,
    model_id         INTEGER     NOT NULL REFERENCES models (id) ON DELETE CASCADE,
    batch_number     VARCHAR(20) NOT NULL,
    manufacture_date DATE        NOT NULL CHECK (manufacture_date <= CURRENT_DATE),
    warranty_months  SMALLINT    NOT NULL CHECK (warranty_months BETWEEN 0 AND 120),
    UNIQUE (model_id, batch_number)
);
COMMENT ON TABLE batches IS 'Партии товаров';

CREATE TABLE location_types (
    id   SERIAL PRIMARY KEY,
    name VARCHAR(20) NOT NULL UNIQUE CHECK (name IN ('склад', 'магазин'))
);
COMMENT ON TABLE location_types IS 'Типы мест хранения';

CREATE TABLE locations (
    id      SERIAL PRIMARY KEY,
    type_id INTEGER      NOT NULL REFERENCES location_types (id) ON DELETE RESTRICT,
    name    VARCHAR(50)  NOT NULL UNIQUE,
    address VARCHAR(100) NOT NULL
);
COMMENT ON TABLE locations IS 'Места хранения';

CREATE TABLE stock_positions (
    id           SERIAL PRIMARY KEY,
    batch_id     INTEGER NOT NULL REFERENCES batches (id) ON DELETE CASCADE,
    location_id  INTEGER NOT NULL REFERENCES locations (id) ON DELETE RESTRICT,
    arrival_date DATE    NOT NULL CHECK (arrival_date <= CURRENT_DATE),
    quantity     INTEGER NOT NULL CHECK (quantity BETWEEN 0 AND 99999)
);
COMMENT ON TABLE stock_positions IS 'Позиции хранения';

CREATE TABLE currencies (
    id       SERIAL PRIMARY KEY,
    name     VARCHAR(50)   NOT NULL,
    code     CHAR(3)       NOT NULL UNIQUE CHECK (code ~ '^[A-Z]{3}$'),
    symbol   VARCHAR(5)    NOT NULL,
    rate_rub NUMERIC(10,4) NOT NULL CHECK (rate_rub > 0)
);
COMMENT ON TABLE currencies IS 'Валюты';

CREATE TABLE prices (
    id             SERIAL PRIMARY KEY,
    model_id       INTEGER       NOT NULL REFERENCES models (id) ON DELETE CASCADE,
    currency_id    INTEGER       NOT NULL REFERENCES currencies (id) ON DELETE RESTRICT,
    price_currency NUMERIC(12,2) NOT NULL CHECK (price_currency > 0),
    price_rub      NUMERIC(12,2) NOT NULL CHECK (price_rub > 0),
    set_at         TIMESTAMP     NOT NULL DEFAULT now()
);
COMMENT ON TABLE prices IS 'Цены (история)';

CREATE TABLE discount_reasons (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL UNIQUE,
    description VARCHAR(255)
);
COMMENT ON TABLE discount_reasons IS 'Причины скидок';

CREATE TABLE discounts (
    id         SERIAL PRIMARY KEY,
    model_id   INTEGER      NOT NULL REFERENCES models (id) ON DELETE CASCADE,
    reason_id  INTEGER      NOT NULL REFERENCES discount_reasons (id) ON DELETE RESTRICT,
    percent    NUMERIC(5,2) NOT NULL CHECK (percent > 0 AND percent < 100),
    date_start DATE         NOT NULL,
    date_end   DATE,
    CHECK (date_end IS NULL OR date_end >= date_start)
);
COMMENT ON TABLE discounts IS 'Скидки';

-- ---------------------------------------------------------------- служебные
CREATE TABLE app_users (
    id                  SERIAL PRIMARY KEY,
    full_name           VARCHAR(100) NOT NULL,
    login               VARCHAR(30)  NOT NULL UNIQUE CHECK (login ~ '^[a-z0-9_.]{3,30}$'),
    password_hash       VARCHAR(100) NOT NULL,           -- BCrypt, пароль в открытом виде не хранится
    role                VARCHAR(10)  NOT NULL CHECK (role IN ('ADMIN','MANAGER','KEEPER','HEAD','SELLER')),
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN     NOT NULL DEFAULT FALSE,
    failed_attempts     SMALLINT     NOT NULL DEFAULT 0,
    locked_until        TIMESTAMP,
    last_seen           TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL DEFAULT now()
);
COMMENT ON TABLE app_users IS 'Пользователи приложения';

-- Сеансы: в базе хранится только SHA-256 от токена, сам токен знает лишь клиент
CREATE TABLE sessions (
    token_hash CHAR(64)    PRIMARY KEY,
    user_id    INTEGER     NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    created_at TIMESTAMP   NOT NULL DEFAULT now(),
    expires_at TIMESTAMP   NOT NULL,
    client_ip  VARCHAR(45)
);

CREATE TABLE audit_log (
    id      BIGSERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES app_users (id) ON DELETE SET NULL,
    action  VARCHAR(40)  NOT NULL,
    details VARCHAR(500),
    ip      VARCHAR(45),
    at      TIMESTAMP    NOT NULL DEFAULT now()
);
COMMENT ON TABLE audit_log IS 'Журнал действий пользователей';

CREATE INDEX ix_models_product      ON models (product_id);
CREATE INDEX ix_batches_model       ON batches (model_id);
CREATE INDEX ix_positions_batch     ON stock_positions (batch_id);
CREATE INDEX ix_positions_arrival   ON stock_positions (arrival_date);
CREATE INDEX ix_prices_model_date   ON prices (model_id, set_at DESC);
CREATE INDEX ix_discounts_model     ON discounts (model_id);
CREATE INDEX ix_sessions_user       ON sessions (user_id);
CREATE INDEX ix_audit_at            ON audit_log (at DESC);

-- ---------------------------------------------------------------- представления
-- Актуальная цена модели: последняя по дате установки
CREATE VIEW v_current_price AS
SELECT DISTINCT ON (p.model_id) p.model_id, p.price_rub, p.price_currency, c.code AS currency
FROM prices p JOIN currencies c ON c.id = p.currency_id
ORDER BY p.model_id, p.set_at DESC, p.id DESC;

-- Действующая скидка модели на сегодня
CREATE VIEW v_active_discount AS
SELECT DISTINCT ON (d.model_id) d.model_id, d.percent, r.name AS reason
FROM discounts d JOIN discount_reasons r ON r.id = d.reason_id
WHERE d.date_start <= CURRENT_DATE AND (d.date_end IS NULL OR d.date_end >= CURRENT_DATE)
ORDER BY d.model_id, d.date_start DESC, d.id DESC;

-- Полная информация о наличии: позиция + модель + цена со скидкой + срок хранения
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
