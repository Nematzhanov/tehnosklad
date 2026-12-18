# SQL-скрипты базы данных «ТехноСклад»

База работает на PostgreSQL 18 в отдельной схеме `project`. Скрипты пронумерованы в порядке развёртывания.

## Состав файлов

| Файл | Что создаёт или меняет |
|---|---|
| `01_schema.sql` | Схема `project`, 18 базовых таблиц, индексы, представления `v_current_price`, `v_active_discount`, `v_stock` |
| `02_seed.sql` | Начальное наполнение (категории, страны, изготовители, товары, модели, партии, остатки, цены, скидки, параметры). Хеши паролей в строках `app_users` заменены заглушками: перед загрузкой подставьте свои BCrypt-хеши |
| `03_photos.sql` | Таблица `model_photos` со связью один к одному с `models` |
| `04_sales.sql` | Таблица продаж `sales` с полями отмены и вычисляемой суммой `total_rub` |
| `05_stock_operations.sql` | Таблица журнала движения товара `stock_operations` |
| `06_discount_period_rates.sql` | Периоды действия скидок (`date_start`, `date_end`, `closed_at`) и таблица курсов валют |
| `07_db_logic.sql` | 3 домена (`money_type`, `percent_type`, `article_type`), 7 функций, 6 процедур (`sp_sell`, `sp_cancel_sale`, `sp_receive`, `sp_move`, `sp_write_off`, `sp_adjust`), 9 триггеров на 5 функциях |
| `07_check_triggers.sql` | Проверка триггеров и процедур в транзакции с `ROLLBACK` (базу не меняет) |
| `08_roles.sql` | 5 групповых ролей СУБД (`ts_seller`, `ts_keeper`, `ts_manager`, `ts_head`, `ts_admin`) и их привилегии. Выполняется от имени администратора СУБД с правом `CREATEROLE` |
| `09_security_fixes.sql` | Идемпотентная миграция: перевод дат в `sessions`, `app_users`, `audit_log` на `TIMESTAMPTZ`, запрет итоговой цены меньше 0,01 руб. в `sp_sell`, защита от повтора номера партии в `sp_receive` |

## Развёртывание с нуля

```bash
for f in 01_schema.sql 03_photos.sql 04_sales.sql 05_stock_operations.sql \
         06_discount_period_rates.sql 07_db_logic.sql 09_security_fixes.sql; do
  psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f "database/$f"
done
```

Затем, после замены BCrypt-заглушек в `02_seed.sql`, загрузите начальные данные и проверьте триггеры:

```bash
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/02_seed.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/07_check_triggers.sql
```

## Быстрая проверка объектов после развёртывания

```sql
SET search_path TO project;

-- Проверка числа таблиц и представлений
SELECT count(*) AS tables_count
FROM information_schema.tables
WHERE table_schema = 'project' AND table_type = 'BASE TABLE';

-- Товары на складе старше двух лет
SELECT * FROM fn_aged_stock(2);

-- Остатки по категориям
SELECT * FROM fn_stock_by_category();

-- Итоги продаж за последние 30 дней
SELECT * FROM fn_sales_summary(CURRENT_DATE - 30, CURRENT_DATE);
```
