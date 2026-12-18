-- =====================================================================
-- ТехноСклад: период действия скидки, курсы валют и цена в валюте (схема project)
-- Скидка действует с date_start по date_end включительно (date_end пусто — бессрочно).
-- Курс валюты обновляет администратор; updated_on — дата последнего изменения.
-- Цена в валюте не хранится, а считается в представлении v_current_price по текущему курсу (ТЗ 5.4.4).
-- =====================================================================
SET search_path TO project;

-- к действующей скидке добавлены даты начала и окончания — их показывает карточка товара
CREATE OR REPLACE VIEW v_active_discount AS
SELECT DISTINCT ON (d.model_id) d.model_id, d.percent, r.name AS reason, d.date_start, d.date_end
FROM discounts d JOIN discount_reasons r ON r.id = d.reason_id
WHERE d.date_start <= CURRENT_DATE AND (d.date_end IS NULL OR d.date_end >= CURRENT_DATE)
ORDER BY d.model_id, d.date_start DESC, d.id DESC;

ALTER TABLE currencies ADD COLUMN IF NOT EXISTS updated_on DATE;
COMMENT ON COLUMN currencies.updated_on IS 'Дата последнего изменения курса';

-- цена в валюте = цена в рублях / курс из справочника; меняется сразу после обновления курса
CREATE OR REPLACE VIEW v_current_price AS
SELECT DISTINCT ON (p.model_id) p.model_id, p.price_rub,
       ROUND(p.price_rub / c.rate_rub, 2)::NUMERIC(12,2) AS price_currency, c.code AS currency
FROM prices p JOIN currencies c ON c.id = p.currency_id
ORDER BY p.model_id, p.set_at DESC, p.id DESC;

ALTER TABLE prices DROP COLUMN IF EXISTS price_currency;
COMMENT ON COLUMN prices.currency_id IS 'Валюта, в которой показывается цена изделия (сама цена в валюте считается в v_current_price)';
