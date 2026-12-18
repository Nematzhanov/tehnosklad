-- =====================================================================
-- ТехноСклад: фотографии моделей техники (схема project)
-- Одна фотография на модель. Сервер принимает JPEG/PNG, проверяет и пересжимает в JPEG
-- (метаданные и посторонние данные в файле не сохраняются). version — первые 16 символов
-- SHA-256 содержимого: по нему приложение понимает, что фото в кэше телефона устарело.
-- =====================================================================
SET search_path TO project;

CREATE TABLE IF NOT EXISTS model_photos (
    model_id   INTEGER     PRIMARY KEY REFERENCES models (id) ON DELETE CASCADE,
    content    BYTEA       NOT NULL CHECK (octet_length(content) BETWEEN 100 AND 3145728),
    mime       VARCHAR(20) NOT NULL DEFAULT 'image/jpeg' CHECK (mime = 'image/jpeg'),
    width      INTEGER     NOT NULL CHECK (width BETWEEN 1 AND 4096),
    height     INTEGER     NOT NULL CHECK (height BETWEEN 1 AND 4096),
    version    CHAR(16)    NOT NULL CHECK (version ~ '^[0-9a-f]{16}$'),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by INTEGER     REFERENCES app_users (id) ON DELETE SET NULL
);

COMMENT ON TABLE model_photos IS 'Фотографии моделей техники';
