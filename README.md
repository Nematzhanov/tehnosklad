# ТехноСклад

Информационная система учёта бытовой техники на складе и в торговом зале магазина. Курсовой проект по дисциплине «Базы данных» (НовГУ им. Ярослава Мудрого, кафедра ИТиС, группа 4092, направление 09.03.01, руководитель Л. Н. Цымбалюк).

Система состоит из трёх уровней: базы данных PostgreSQL 18 (схема `project`), серверного приложения на Java 21 с Spring Boot 4.1.1 (HTTPS на порту `8443`, 35 методов REST API) и мобильного клиента для Android на Java (minSdk 28, Material 1.12, интерфейс собран кодом без XML). Клиент обращается к базе только через сервер.

## Структура репозитория

```text
tehnosklad/
├── database/              SQL-скрипты создания, заполнения, логики и ролей БД (01..09)
├── server/                серверная часть (Spring Boot, Java 21)
│   ├── src/               исходный код REST API, безопасности и планировщика
│   ├── scripts/           скрипты резервного копирования и проверки безопасности
│   ├── .env.example       шаблон переменных окружения без секретов
│   ├── pom.xml            конфигурация Maven
│   └── run.sh             запуск сервера с объявлением в локальной сети через Bonjour
├── android/               мобильное приложение (Android, Java)
│   └── app/src/           экраны, сетевой слой, пиннинг сертификата и модульные тесты
└── docs/                  документация и схемы
    ├── diagrams/          диаграммы IDEF0, UML, Ганта, ER, реляционная, IDEF1X, pgAdmin ERD
    ├── roles.md           матрица прав пяти ролей
    └── Пояснительная записка.pdf
```

Файлы с реальными паролями, закрытыми ключами и дампами (`.env.local`, `SEED-PASSWORDS.local.txt`, `tls/server.p12`, `backups/*.dump`) в репозиторий не входят. В `database/02_seed.sql` вместо рабочих BCrypt-хешей стоят заглушки, которые нужно заменить перед загрузкой тестовых учётных записей.

## База данных и SQL

Все объекты размещены в схеме `project`. В ней 21 таблица, 27 внешних ключей, 3 домена (`money_type`, `percent_type`, `article_type`), 3 представления, 7 хранимых функций, 6 процедур, 9 триггеров на 5 триггерных функциях и 5 групповых ролей.

### Порядок выполнения SQL-скриптов

Подробный разбор каждого скрипта лежит в [database/README.md](database/README.md). Чтобы развернуть схему с нуля в пустой базе PostgreSQL, скрипты запускают последовательно:

```bash
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/01_schema.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/03_photos.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/04_sales.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/05_stock_operations.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/06_discount_period_rates.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/07_db_logic.sql
psql -v ON_ERROR_STOP=1 -h HOST -U USER -d DBNAME -f database/09_security_fixes.sql
```

После создания структуры можно загрузить тестовые данные из `database/02_seed.sql` (предварительно подставив свои BCrypt-хеши для пяти учётных записей в конце файла) и при наличии прав администратора СУБД (`CREATEROLE`) выполнить `database/08_roles.sql`. Скрипт `database/07_check_triggers.sql` проверяет работу триггеров и процедур внутри транзакции с откатом (`ROLLBACK`), поэтому рабочие данные он не меняет.

### Основные таблицы схемы `project`

| Группа | Таблицы | Назначение |
|---|---|---|
| Каталог и характеристики | `categories`, `countries`, `manufacturers`, `products`, `models`, `parameters`, `parameter_values`, `model_photos` | Справочники категорий, стран, изготовителей, моделей, технических параметров и фотографий (`model_photos` связана с `models` один к одному) |
| Склад и остатки | `location_types`, `locations`, `batches`, `stock_positions` | Партии с датой выпуска и гарантией, места хранения (склад и торговый зал), текущие остатки с датой поступления |
| Цены и скидки | `currencies`, `prices`, `discount_reasons`, `discounts` | Курсы валют, история рублёвых цен, причины и периоды действия скидок |
| Операции и аудит | `sales`, `stock_operations`, `app_users`, `sessions`, `audit_log` | Продажи с возможностью отмены, журнал движения товара, учётные записи, хеши токенов сеансов, журнал действий |

### Примеры работы с базой на SQL

Перед запросами удобно указать схему по умолчанию:

```sql
SET search_path TO project;
```

Просмотр текущего наличия со стоимостью, действующей скидкой и сроком хранения через представление `v_stock`:

```sql
SELECT article, product, category, location, quantity,
       price_rub, discount_pct, price_final, total_rub, days_in_stock
FROM v_stock
WHERE quantity > 0
ORDER BY days_in_stock DESC;
```

Отчёт по залежалым товарам старше двух лет и от одного до двух лет (обязательный запрос по теме курсового проекта) через функцию `fn_aged_stock`:

```sql
(SELECT 'более 2 лет' AS period, article, product,
        to_char(arrival_date, 'DD.MM.YYYY') AS arrival,
        days_in_stock, quantity, total_rub
 FROM fn_aged_stock(2)
 ORDER BY days_in_stock DESC LIMIT 5)
UNION ALL
(SELECT 'от 1 до 2 лет', article, product,
        to_char(arrival_date, 'DD.MM.YYYY'),
        days_in_stock, quantity, total_rub
 FROM fn_aged_stock(1)
 ORDER BY days_in_stock DESC LIMIT 5);
```

Наличие и стоимость техники по функциональному назначению (категориям) с разбивкой на склад и торговый зал через функцию `fn_stock_by_category`:

```sql
SELECT category, models_count, warehouse_qty, shop_qty, total_qty, total_rub
FROM fn_stock_by_category();
```

Пересчёт цены модели в валюту по актуальному курсу из `currencies`:

```sql
SELECT fn_price_in_currency(1, 'USD') AS price_usd,
       fn_price_in_currency(1, 'EUR') AS price_eur;
```

Все изменения остатков проходят через хранимые процедуры с флагом `SECURITY DEFINER`, блокировкой `FOR UPDATE` и автоматической записью в журнал `stock_operations` триггером `stock_journal`:

```sql
-- Приёмка новой партии на склад (location_id должен относиться к типу «склад»)
CALL sp_receive(1, 1, 5, DATE '2026-10-15', 1, NULL);

-- Перемещение со склада в торговый зал
CALL sp_move(1, 2, 2, 1);

-- Продажа товара с позиции хранения (p_position_id, p_quantity, p_user_id)
CALL sp_sell(1, 1, 3, NULL);

-- Отмена продажи с возвратом товара на то же место хранения
CALL sp_cancel_sale(1, 3);
```

Бизнес-ошибки процедуры возвращают через пользовательские коды `SQLSTATE`: `TS400` при некорректных данных или нехватке остатка, `TS404` если запись не найдена, `TS409` при конфликте состояния (например, при попытке повторно отменить продажу).

Регламентное закрытие истёкших скидок выполняет функция `fn_close_expired_discounts()`. На сервере её вызывает планировщик `DbEvents` при запуске и ежедневно в 00:05.

```sql
SELECT fn_close_expired_discounts();
```

## Серверная часть (`server/`)

Сервер написан на Java 21 и Spring Boot 4.1.1, работает с PostgreSQL через параметризованные запросы `JdbcClient` без ORM.

### Подготовка и запуск

1. Создайте файл `server/.env.local` на основе `server/.env.example` и укажите параметры подключения к PostgreSQL и пароль хранилища TLS.
2. Поместите PKCS12-хранилище сертификата в `server/tls/server.p12` (алиас `tehnosklad`).
3. Соберите JAR и запустите сервер:

```bash
cd server
mvn -q -DskipTests package
./run.sh
```

Скрипт `run.sh` поднимает HTTPS на порту `8443` и объявляет сервис `_tehnosklad._tcp` через Bonjour, чтобы Android-приложение находило сервер в локальной сети автоматически.

### Безопасность и роли

В системе пять ролей: продавец, кладовщик, менеджер магазина, руководитель и администратор. Полная матрица прав описана в [docs/roles.md](docs/roles.md) и продублирована в СУБД (`database/08_roles.sql`).

Пароли хранятся в виде хешей BCrypt (cost 12). После пяти неудачных попыток входа учётная запись блокируется на 5 минут, при этом сервер всегда возвращает ответ о блокировке независимо от того, верен ли пароль. Ограничение частоты запросов (`RateLimitFilter`, 10 запросов в минуту с одного IP) действует на вход и на смену пароля. Токен сеанса живёт 12 часов, в таблице `sessions` сохраняется только его хеш SHA-256. При временном пароле доступны только смена пароля, выход и просмотр профиля.

Скрипт `server/scripts/backup.sh` ежедневно делает бинарную копию схемы `project` через `pg_dump -Fc` и хранит 30 последних архивов. Автоматическую проверку API и прав ролей (105 проверок) запускает `server/scripts/run_tests.sh`.

## Мобильное приложение (`android/`)

Клиент для Android написан на Java (minSdk 28, Material 1.12). Интерфейс собран программно без XML-разметки и открывается в одном окне `MainActivity` с тремя вкладками: «Главная», «Товары» и «Отчёты».

Соединение идёт по HTTPS с проверкой сертификата сервера (`app/src/main/res/raw/tehnosklad_server.pem`, класс `Tls.java`). В `AndroidManifest.xml` отключено резервное копирование (`allowBackup="false"`). При экспорте отчётов в CSV экранируются значения, начинающиеся с символов формул Excel (`=`, `+`, `-`, `@`).

Сборка и запуск модульных тестов (7 тестов в `AgeAndMoneyTest`):

```bash
cd android
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Документация и схемы (`docs/`)

В папке `docs/` лежат итоговая пояснительная записка ([Пояснительная записка.pdf](docs/%D0%9F%D0%BE%D1%8F%D1%81%D0%BD%D0%B8%D1%82%D0%B5%D0%BB%D1%8C%D0%BD%D0%B0%D1%8F%20%D0%B7%D0%B0%D0%BF%D0%B8%D1%81%D0%BA%D0%B0.pdf)), матрица прав ([roles.md](docs/roles.md)) и 9 диаграмм в `docs/diagrams/`: группы пользователей (`B1_users.png`), диаграмма прецедентов UML (`B2_usecase.png`), IDEF0 A-0 и A0 (`A1_context.png`, `A2_decomposition.png`), диаграмма Ганта (`gantt_kp.png`), ER-модель (`V1_er.png`), реляционная модель (`V2_relational.png`), модель IDEF1X (`V3_idef1x.png`) и схема данных из pgAdmin 4 (`A8_erd.png`).
