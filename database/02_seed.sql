SET search_path TO project;
BEGIN;
INSERT INTO categories(name,description) VALUES('Холодильники','Холодильники, морозильные камеры');
INSERT INTO categories(name,description) VALUES('Стиральные машины','Стиральные и сушильные машины');
INSERT INTO categories(name,description) VALUES('Видеотехника','Телевизоры, проекторы');
INSERT INTO categories(name,description) VALUES('Бытовые приборы','Мелкая бытовая техника');
INSERT INTO countries(name) VALUES('Беларусь');
INSERT INTO countries(name) VALUES('Германия');
INSERT INTO countries(name) VALUES('Италия');
INSERT INTO countries(name) VALUES('Китай');
INSERT INTO countries(name) VALUES('Нидерланды');
INSERT INTO countries(name) VALUES('Республика Корея');
INSERT INTO countries(name) VALUES('Россия');
INSERT INTO countries(name) VALUES('Турция');
INSERT INTO countries(name) VALUES('Франция');
INSERT INTO countries(name) VALUES('Япония');
INSERT INTO manufacturers(country_id,name) SELECT id,'Beko' FROM countries WHERE name='Турция';
INSERT INTO manufacturers(country_id,name) SELECT id,'Bosch' FROM countries WHERE name='Германия';
INSERT INTO manufacturers(country_id,name) SELECT id,'Candy' FROM countries WHERE name='Италия';
INSERT INTO manufacturers(country_id,name) SELECT id,'Haier' FROM countries WHERE name='Китай';
INSERT INTO manufacturers(country_id,name) SELECT id,'Hisense' FROM countries WHERE name='Китай';
INSERT INTO manufacturers(country_id,name) SELECT id,'Indesit' FROM countries WHERE name='Италия';
INSERT INTO manufacturers(country_id,name) SELECT id,'LG' FROM countries WHERE name='Республика Корея';
INSERT INTO manufacturers(country_id,name) SELECT id,'Philips' FROM countries WHERE name='Нидерланды';
INSERT INTO manufacturers(country_id,name) SELECT id,'Redmond' FROM countries WHERE name='Россия';
INSERT INTO manufacturers(country_id,name) SELECT id,'Samsung' FROM countries WHERE name='Республика Корея';
INSERT INTO manufacturers(country_id,name) SELECT id,'Sony' FROM countries WHERE name='Япония';
INSERT INTO manufacturers(country_id,name) SELECT id,'Tefal' FROM countries WHERE name='Франция';
INSERT INTO manufacturers(country_id,name) SELECT id,'Xiaomi' FROM countries WHERE name='Китай';
INSERT INTO manufacturers(country_id,name) SELECT id,'Атлант' FROM countries WHERE name='Беларусь';
INSERT INTO location_types(name) VALUES('склад'),('магазин');
INSERT INTO locations(type_id,name,address) VALUES
 ((SELECT id FROM location_types WHERE name='склад'),'Центральный склад','г. Великий Новгород, ул. Магистральная, 12'),
 ((SELECT id FROM location_types WHERE name='склад'),'Склад магазина','г. Великий Новгород, ул. Большая Московская, 37'),
 ((SELECT id FROM location_types WHERE name='магазин'),'Торговый зал магазина','г. Великий Новгород, ул. Большая Московская, 37');
INSERT INTO currencies(name,code,symbol,rate_rub) VALUES ('Российский рубль','RUB','₽',1),('Доллар США','USD','$',82.5),('Евро','EUR','€',95),('Китайский юань','CNY','¥',11.4);
INSERT INTO discount_reasons(name) VALUES('Длительное хранение на складе (более 1 года)');
INSERT INTO discount_reasons(name) VALUES('Длительное хранение на складе (более 2 лет)');
INSERT INTO discount_reasons(name) VALUES('Выставочный образец');
INSERT INTO discount_reasons(name) VALUES('Повреждение упаковки');
INSERT INTO discount_reasons(name) VALUES('Сезонная акция');
INSERT INTO discount_reasons(name) VALUES('Снятие модели с производства');
INSERT INTO parameters(name,unit) VALUES('Общий объём','л');
INSERT INTO parameters(name,unit) VALUES('Класс энергопотребления',NULL);
INSERT INTO parameters(name,unit) VALUES('Система No Frost',NULL);
INSERT INTO parameters(name,unit) VALUES('Габариты (В×Ш×Г)','см');
INSERT INTO parameters(name,unit) VALUES('Цвет',NULL);
INSERT INTO parameters(name,unit) VALUES('Максимальная загрузка','кг');
INSERT INTO parameters(name,unit) VALUES('Скорость отжима','об/мин');
INSERT INTO parameters(name,unit) VALUES('Диагональ экрана','дюйм');
INSERT INTO parameters(name,unit) VALUES('Разрешение экрана','пикс.');
INSERT INTO parameters(name,unit) VALUES('Мощность','Вт');
INSERT INTO products(category_id,name) SELECT id,'Холодильник двухкамерный' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Холодильник двухкамерный' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='Атлант'),'ХМ 4625-101','ХМ 4625-101');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),'П-2023-001','2023-03-15',36);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM currencies WHERE code='RUB'),42990.0,42990.0,'2023-06-01');
INSERT INTO products(category_id,name) SELECT id,'Холодильник двухкамерный No Frost' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Холодильник двухкамерный No Frost' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='Bosch'),'KGN39VI25R','KGN39VI25R');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),'П-2024-002','2024-01-20',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM currencies WHERE code='EUR'),842.0,79990.0,'2024-04-10');
INSERT INTO products(category_id,name) SELECT id,'Холодильник Side-by-Side' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Холодильник Side-by-Side' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='Samsung'),'RS62R5031B4','RS62R5031B4');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),'П-2025-003','2025-02-10',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM currencies WHERE code='USD'),1696.85,139990.0,'2025-04-02');
INSERT INTO products(category_id,name) SELECT id,'Холодильник двухкамерный' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Холодильник двухкамерный' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='LG'),'GA-B509CQSL','GA-B509CQSL');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),'П-2024-004','2024-06-05',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM currencies WHERE code='USD'),787.76,64990.0,'2024-08-19');
INSERT INTO products(category_id,name) SELECT id,'Холодильник многодверный' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Холодильник многодверный' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='Haier'),'HB18FGSAAARU','HB18FGSAAARU');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),'П-2025-005','2025-09-01',36);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM currencies WHERE code='CNY'),10525.44,119990.0,'2025-11-05');
INSERT INTO products(category_id,name) SELECT id,'Морозильная камера' FROM categories WHERE name='Холодильники' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Морозильная камера' AND c.name='Холодильники'),
 (SELECT id FROM manufacturers WHERE name='Атлант'),'М 7184-100','М 7184-100');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='М 7184-100'),'П-2022-006','2022-11-25',36);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM currencies WHERE code='RUB'),34990.0,34990.0,'2023-02-01');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM discount_reasons WHERE name='Длительное хранение на складе (более 2 лет)'),25.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина фронтальная' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина фронтальная' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='Bosch'),'WAN2410KPL','WAN2410KPL');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),'П-2023-007','2023-05-12',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),(SELECT id FROM currencies WHERE code='EUR'),578.84,54990.0,'2023-09-07');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина узкая' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина узкая' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='Indesit'),'IWSB 51051','IWSB 51051');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),'П-2023-008','2023-08-30',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM currencies WHERE code='EUR'),263.05,24990.0,'2023-11-15');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM discount_reasons WHERE name='Длительное хранение на складе (более 2 лет)'),20.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина с сушкой' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина с сушкой' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='Samsung'),'WD80T4046CE','WD80T4046CE');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),'П-2025-009','2025-04-18',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),(SELECT id FROM currencies WHERE code='USD'),908.97,74990.0,'2025-06-23');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина фронтальная' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина фронтальная' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='LG'),'F2J3WS2W','F2J3WS2W');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),'П-2024-010','2024-10-02',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM currencies WHERE code='USD'),484.73,39990.0,'2025-01-14');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM discount_reasons WHERE name='Сезонная акция'),12.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина узкая' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина узкая' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='Beko'),'WSPE6H616W','WSPE6H616W');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),'П-2025-011','2025-07-07',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),(SELECT id FROM currencies WHERE code='EUR'),294.63,27990.0,'2025-09-09');
INSERT INTO products(category_id,name) SELECT id,'Стиральная машина вертикальная' FROM categories WHERE name='Стиральные машины' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Стиральная машина вертикальная' AND c.name='Стиральные машины'),
 (SELECT id FROM manufacturers WHERE name='Candy'),'CST G270L/1-07','CST G270L/1-07');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),'П-2024-012','2024-03-22',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),(SELECT id FROM currencies WHERE code='EUR'),336.74,31990.0,'2024-06-11');
INSERT INTO products(category_id,name) SELECT id,'Телевизор 55" 4K QLED' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Телевизор 55" 4K QLED' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='Samsung'),'QE55Q60DAU','QE55Q60DAU');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),'П-2025-013','2025-03-01',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),(SELECT id FROM currencies WHERE code='USD'),848.36,69990.0,'2025-05-20');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),(SELECT id FROM discount_reasons WHERE name='Выставочный образец'),7.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Телевизор 65" OLED' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Телевизор 65" OLED' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='LG'),'OLED65C4RLA','OLED65C4RLA');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='OLED65C4RLA'),'П-2024-014','2024-09-15',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='OLED65C4RLA'),(SELECT id FROM currencies WHERE code='USD'),2302.91,189990.0,'2024-11-28');
INSERT INTO products(category_id,name) SELECT id,'Телевизор 50" 4K' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Телевизор 50" 4K' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='Sony'),'KD-50X75WL','KD-50X75WL');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),'П-2023-015','2023-06-20',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),(SELECT id FROM currencies WHERE code='USD'),727.15,59990.0,'2023-08-25');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),(SELECT id FROM discount_reasons WHERE name='Длительное хранение на складе (более 1 года)'),15.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Телевизор 43" Smart TV' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Телевизор 43" Smart TV' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='Xiaomi'),'L43M8-A2','L43M8-A2');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='L43M8-A2'),'П-2025-016','2025-08-11',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='L43M8-A2'),(SELECT id FROM currencies WHERE code='CNY'),2455.26,27990.0,'2025-10-02');
INSERT INTO products(category_id,name) SELECT id,'Телевизор 58" 4K' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Телевизор 58" 4K' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='Hisense'),'58A6K','58A6K');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='58A6K'),'П-2024-017','2024-04-03',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='58A6K'),(SELECT id FROM currencies WHERE code='CNY'),3420.18,38990.0,'2024-06-17');
INSERT INTO products(category_id,name) SELECT id,'Проектор портативный' FROM categories WHERE name='Видеотехника' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Проектор портативный' AND c.name='Видеотехника'),
 (SELECT id FROM manufacturers WHERE name='Philips'),'NeoPix 330','NeoPix 330');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='NeoPix 330'),'П-2023-018','2023-02-14',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='NeoPix 330'),(SELECT id FROM currencies WHERE code='EUR'),263.05,24990.0,'2023-04-03');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='NeoPix 330'),(SELECT id FROM discount_reasons WHERE name='Снятие модели с производства'),30.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Пылесос беспроводной' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Пылесос беспроводной' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Bosch'),'BCS71PET','BCS71PET');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='BCS71PET'),'П-2025-019','2025-01-28',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='BCS71PET'),(SELECT id FROM currencies WHERE code='EUR'),315.68,29990.0,'2025-03-11');
INSERT INTO products(category_id,name) SELECT id,'Микроволновая печь' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Микроволновая печь' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Samsung'),'MS23K3513AK','MS23K3513AK');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='MS23K3513AK'),'П-2024-020','2024-02-09',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='MS23K3513AK'),(SELECT id FROM currencies WHERE code='USD'),145.33,11990.0,'2024-03-29');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='MS23K3513AK'),(SELECT id FROM discount_reasons WHERE name='Повреждение упаковки'),5.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Чайник электрический' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Чайник электрический' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Tefal'),'KO6931','KO6931');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='KO6931'),'П-2025-021','2025-06-17',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='KO6931'),(SELECT id FROM currencies WHERE code='EUR'),47.26,4490.0,'2025-08-04');
INSERT INTO products(category_id,name) SELECT id,'Мультиварка' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Мультиварка' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Redmond'),'RMC-M90','RMC-M90');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='RMC-M90'),'П-2023-022','2023-09-05',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='RMC-M90'),(SELECT id FROM currencies WHERE code='RUB'),6990.0,6990.0,'2023-10-20');
INSERT INTO discounts(model_id,reason_id,percent,date_start) VALUES((SELECT id FROM models WHERE article='RMC-M90'),(SELECT id FROM discount_reasons WHERE name='Длительное хранение на складе (более 1 года)'),10.0,'2026-09-01');
INSERT INTO products(category_id,name) SELECT id,'Утюг паровой' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Утюг паровой' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Philips'),'DST7020/20','DST7020/20');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='DST7020/20'),'П-2024-023','2024-11-12',24);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='DST7020/20'),(SELECT id FROM currencies WHERE code='EUR'),94.63,8990.0,'2025-01-22');
INSERT INTO products(category_id,name) SELECT id,'Робот-пылесос' FROM categories WHERE name='Бытовые приборы' ON CONFLICT DO NOTHING;
INSERT INTO models(product_id,manufacturer_id,article,name) VALUES(
 (SELECT p.id FROM products p JOIN categories c ON c.id=p.category_id WHERE p.name='Робот-пылесос' AND c.name='Бытовые приборы'),
 (SELECT id FROM manufacturers WHERE name='Xiaomi'),'Robot Vacuum S20','Robot Vacuum S20');
INSERT INTO batches(model_id,batch_number,manufacture_date,warranty_months) VALUES((SELECT id FROM models WHERE article='Robot Vacuum S20'),'П-2025-024','2025-10-01',12);
INSERT INTO prices(model_id,currency_id,price_currency,price_rub,set_at) VALUES((SELECT id FROM models WHERE article='Robot Vacuum S20'),(SELECT id FROM currencies WHERE code='CNY'),2192.11,24990.0,'2026-01-16');
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='ХМ 4625-101') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-06-01',6);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='ХМ 4625-101') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-05-14',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KGN39VI25R') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2024-04-10',4);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KGN39VI25R') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-02-20',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='RS62R5031B4') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-04-02',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='RS62R5031B4') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-04-02',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='GA-B509CQSL') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2024-08-19',5);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='GA-B509CQSL') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-01-12',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='HB18FGSAAARU') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-11-05',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='HB18FGSAAARU') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-11-05',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='М 7184-100') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-02-01',4);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WAN2410KPL') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-09-07',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WAN2410KPL') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-06-30',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='IWSB 51051') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-11-15',7);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WD80T4046CE') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-06-23',4);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WD80T4046CE') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-06-23',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='F2J3WS2W') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-01-14',6);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='F2J3WS2W') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-04-01',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WSPE6H616W') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-09-09',5);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='WSPE6H616W') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-09-09',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='CST G270L/1-07') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2024-06-11',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='QE55Q60DAU') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-05-20',8);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='QE55Q60DAU') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-05-20',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='OLED65C4RLA') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2024-11-28',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='OLED65C4RLA') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-12-03',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KD-50X75WL') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-08-25',5);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KD-50X75WL') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2024-03-02',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='L43M8-A2') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-10-02',10);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='L43M8-A2') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-09-21',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='58A6K') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2024-06-17',4);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='58A6K') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-02-01',1);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='NeoPix 330') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-04-03',6);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='BCS71PET') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-03-11',6);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='BCS71PET') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-08-08',2);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='MS23K3513AK') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2024-03-29',9);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='MS23K3513AK') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-07-01',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KO6931') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-08-04',15);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='KO6931') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-09-02',6);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='RMC-M90') LIMIT 1),(SELECT id FROM locations WHERE name='Центральный склад'),'2023-10-20',12);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='RMC-M90') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2025-03-15',4);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='DST7020/20') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2025-01-22',8);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='DST7020/20') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-05-05',3);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='Robot Vacuum S20') LIMIT 1),(SELECT id FROM locations WHERE name='Склад магазина'),'2026-01-16',5);
INSERT INTO stock_positions(batch_id,location_id,arrival_date,quantity) VALUES((SELECT id FROM batches WHERE model_id=(SELECT id FROM models WHERE article='Robot Vacuum S20') LIMIT 1),(SELECT id FROM locations WHERE name='Торговый зал магазина'),'2026-09-30',2);
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM parameters WHERE name='Общий объём'),'378') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM parameters WHERE name='Система No Frost'),'нет') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'196×59,5×62,5') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='ХМ 4625-101'),(SELECT id FROM parameters WHERE name='Цвет'),'белый') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM parameters WHERE name='Общий объём'),'368') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A++') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM parameters WHERE name='Система No Frost'),'да') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'203×60×66') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KGN39VI25R'),(SELECT id FROM parameters WHERE name='Цвет'),'нержавеющая сталь') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM parameters WHERE name='Общий объём'),'647') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A+') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM parameters WHERE name='Система No Frost'),'да') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'178×91,2×71,6') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RS62R5031B4'),(SELECT id FROM parameters WHERE name='Цвет'),'чёрный') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM parameters WHERE name='Общий объём'),'384') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A++') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM parameters WHERE name='Система No Frost'),'да') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'203×59,5×68,2') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='GA-B509CQSL'),(SELECT id FROM parameters WHERE name='Цвет'),'серебристый') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM parameters WHERE name='Общий объём'),'650') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A+') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM parameters WHERE name='Система No Frost'),'да') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'190×83×70') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='HB18FGSAAARU'),(SELECT id FROM parameters WHERE name='Цвет'),'чёрное стекло') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM parameters WHERE name='Общий объём'),'170') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A+') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM parameters WHERE name='Система No Frost'),'нет') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'150×60×63') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='М 7184-100'),(SELECT id FROM parameters WHERE name='Цвет'),'белый') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'9') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1400') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WAN2410KPL'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'84,8×59,8×59') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A+') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'5') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1000') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='IWSB 51051'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'85×60×40') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'8') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1400') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WD80T4046CE'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'85×60×60') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A+++') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'6,5') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1200') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='F2J3WS2W'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'85×60×44') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'6') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1600') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='WSPE6H616W'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'84×60×44') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),(SELECT id FROM parameters WHERE name='Класс энергопотребления'),'A') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),(SELECT id FROM parameters WHERE name='Максимальная загрузка'),'7') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),(SELECT id FROM parameters WHERE name='Скорость отжима'),'1200') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='CST G270L/1-07'),(SELECT id FROM parameters WHERE name='Габариты (В×Ш×Г)'),'88×40×60') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),(SELECT id FROM parameters WHERE name='Диагональ экрана'),'55') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'3840×2160') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='QE55Q60DAU'),(SELECT id FROM parameters WHERE name='Мощность'),'120') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='OLED65C4RLA'),(SELECT id FROM parameters WHERE name='Диагональ экрана'),'65') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='OLED65C4RLA'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'3840×2160') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='OLED65C4RLA'),(SELECT id FROM parameters WHERE name='Мощность'),'160') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),(SELECT id FROM parameters WHERE name='Диагональ экрана'),'50') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'3840×2160') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KD-50X75WL'),(SELECT id FROM parameters WHERE name='Мощность'),'115') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='L43M8-A2'),(SELECT id FROM parameters WHERE name='Диагональ экрана'),'43') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='L43M8-A2'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'1920×1080') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='L43M8-A2'),(SELECT id FROM parameters WHERE name='Мощность'),'75') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='58A6K'),(SELECT id FROM parameters WHERE name='Диагональ экрана'),'58') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='58A6K'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'3840×2160') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='58A6K'),(SELECT id FROM parameters WHERE name='Мощность'),'130') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='NeoPix 330'),(SELECT id FROM parameters WHERE name='Разрешение экрана'),'1920×1080') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='NeoPix 330'),(SELECT id FROM parameters WHERE name='Мощность'),'65') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='BCS71PET'),(SELECT id FROM parameters WHERE name='Мощность'),'450') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='BCS71PET'),(SELECT id FROM parameters WHERE name='Цвет'),'серый') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='MS23K3513AK'),(SELECT id FROM parameters WHERE name='Общий объём'),'23') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='MS23K3513AK'),(SELECT id FROM parameters WHERE name='Мощность'),'800') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KO6931'),(SELECT id FROM parameters WHERE name='Общий объём'),'1,7') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='KO6931'),(SELECT id FROM parameters WHERE name='Мощность'),'2400') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RMC-M90'),(SELECT id FROM parameters WHERE name='Общий объём'),'5') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='RMC-M90'),(SELECT id FROM parameters WHERE name='Мощность'),'860') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='DST7020/20'),(SELECT id FROM parameters WHERE name='Мощность'),'2600') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='DST7020/20'),(SELECT id FROM parameters WHERE name='Цвет'),'синий') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='Robot Vacuum S20'),(SELECT id FROM parameters WHERE name='Мощность'),'55') ON CONFLICT DO NOTHING;
INSERT INTO parameter_values(model_id,parameter_id,value) VALUES((SELECT id FROM models WHERE article='Robot Vacuum S20'),(SELECT id FROM parameters WHERE name='Цвет'),'белый') ON CONFLICT DO NOTHING;
INSERT INTO app_users(full_name,login,password_hash,role,active) VALUES('Петров Алексей','admin','$2b$12$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH_BEFORE_SEEDING_DB00','ADMIN',TRUE);
INSERT INTO app_users(full_name,login,password_hash,role,active) VALUES('Смирнова Ольга','manager','$2b$12$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH_BEFORE_SEEDING_DB00','MANAGER',TRUE);
INSERT INTO app_users(full_name,login,password_hash,role,active) VALUES('Кузнецов Дмитрий','seller','$2b$12$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH_BEFORE_SEEDING_DB00','SELLER',TRUE);
INSERT INTO app_users(full_name,login,password_hash,role,active) VALUES('Иванова Мария','keeper','$2b$12$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH_BEFORE_SEEDING_DB00','KEEPER',TRUE);
INSERT INTO app_users(full_name,login,password_hash,role,active) VALUES('Соколов Игорь','head','$2b$12$REPLACE_WITH_YOUR_OWN_BCRYPT_HASH_BEFORE_SEEDING_DB00','HEAD',FALSE);
COMMIT;
