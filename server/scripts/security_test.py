"""Проверка API: нормальная работа, уровни доступа ролей, поддельные и некорректные запросы.
Из SEED-PASSWORDS.local.txt берётся только пароль администратора (он не выводится). Для каждой роли тест
создаёт временного сотрудника qa_*, а для операций — тестовый товар QA-…; в конце всё это удаляется.
Записи журналов о тестовом товаре удаляет scripts/run_tests.sh."""
import io, json, os, secrets, ssl, sys, urllib.request, urllib.error
BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:8443"
# доверяем только сертификату нашего сервера
CTX = ssl.create_default_context(cafile=os.path.join(os.path.dirname(__file__), "..", "tls", "server.pem"))
pw = dict(l.split("\t") for l in open("SEED-PASSWORDS.local.txt").read().strip().splitlines()[1:])
ok = fail = 0

def call(method, path, body=None, token=None, raw=None, ctype="application/json"):
    data = raw if raw is not None else (json.dumps(body).encode() if body is not None else None)
    r = urllib.request.Request(BASE + path, data=data, method=method)
    if data is not None: r.add_header("Content-Type", ctype)
    if token: r.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(r, context=CTX) as resp: return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        txt = e.read()
        try: return e.code, json.loads(txt)
        except Exception: return e.code, txt.decode(errors="replace")[:200]

def check(name, cond, info=""):
    global ok, fail
    if cond: ok += 1; print("  ✓", name)
    else: fail += 1; print("  ✗", name, info)

def login(l): s, b = call("POST", "/api/auth/login", {"login": l, "password": pw[l]}); return b["token"] if s == 200 else None

print("Вход и данные")
adm = login("admin")
# временные сотрудники для каждой роли: настоящие учётные записи (их пароли могли смениться) не трогаем
qa_ids = []
def temp_user(role, name):
    lg = "qa_" + role.lower() + "_" + secrets.token_hex(3)
    s, b = call("POST", "/api/users", {"fullName": name, "login": lg, "role": role}, token=adm)
    if s != 200: return None
    qa_ids.append(next(u["id"] for u in call("GET", "/api/users", token=adm)[1] if u["login"] == lg))
    tmp = b["temporaryPassword"]
    s2, b2 = call("POST", "/api/auth/login", {"login": lg, "password": tmp})
    if s2 != 200: return None
    tok = b2["token"]
    # с временным паролем рабочие эндпоинты недоступны до смены пароля
    if call("GET", "/api/products", token=tok)[0] != 403: return None
    new_pw = "QaPass" + secrets.token_hex(4) + "9"
    if call("POST", "/api/auth/password", {"oldPassword": tmp, "newPassword": new_pw}, token=tok)[0] != 200: return None
    return tok
sel = temp_user("SELLER", "Тестов Продавец"); kee = temp_user("KEEPER", "Тестов Кладовщик")
man = temp_user("MANAGER", "Тестов Менеджер"); head = temp_user("HEAD", "Тестов Руководитель")
check("вход администратора и временных продавца, кладовщика, менеджера, руководителя", adm and sel and kee and man and head)
s, b = call("GET", "/api/products", token=adm); check("список товаров 24", s == 200 and len(b) == 24, s)
s, b = call("GET", "/api/reports/categories", token=adm); check("отчёт по назначению", s == 200 and len(b) == 4)
s, b1 = call("GET", "/api/reports/aged?years=1", token=adm); s2, b2 = call("GET", "/api/reports/aged?years=2", token=adm)
check("отчёты >1 и >2 лет", s == 200 and s2 == 200 and len(b2) > 0, (len(b1), len(b2)))

print("Без входа и с поддельным токеном")
check("без токена → 401", call("GET", "/api/products")[0] == 401)
check("выдуманный токен → 401", call("GET", "/api/products", token="A" * 43)[0] == 401)
check("мусорный токен → 401", call("GET", "/api/products", token="' OR 1=1 --")[0] == 401)
check("неизвестный адрес → 401/404, не 500", call("GET", "/api/../etc/passwd")[0] in (400, 401, 404))

print("Подбор пароля и SQL-инъекции во входе")
s, b = call("POST", "/api/auth/login", {"login": "admin' OR '1'='1", "password": "x"}); check("инъекция в логине → 400", s == 400, s)
s, b = call("POST", "/api/auth/login", {"login": "nosuchuser", "password": "x"}); check("нет пользователя → 401 без подсказки", s == 401 and "Неверный логин или пароль" in b["message"])
s, b = call("POST", "/api/auth/login", {"login": "head", "password": pw["head"]}); check("заблокированный сотрудник → 403", s == 403, s)
lock_login = "qa_lock_" + secrets.token_hex(3)
s, b = call("POST", "/api/users", {"fullName": "Тестов Подбор", "login": lock_login, "role": "SELLER"}, token=adm)
lock_pw = b.get("temporaryPassword") if s == 200 else None
if s == 200: qa_ids.append(next(u["id"] for u in call("GET", "/api/users", token=adm)[1] if u["login"] == lock_login))
for i in range(5): call("POST", "/api/auth/login", {"login": lock_login, "password": "wrong"})
s, b = call("POST", "/api/auth/login", {"login": lock_login, "password": lock_pw}); check("после 5 ошибок вход заблокирован → 429", s == 429, s)

print("Права ролей")
s, b = call("POST", "/api/products", {}, token=sel); check("продавец не создаёт товар → 403", s == 403, s)
s, b = call("GET", "/api/users", token=sel); check("продавец не видит пользователей → 403", s == 403, s)
s, b = call("PUT", "/api/products/1/discount", {"percent": 10, "reason": "Сезонная акция"}, token=kee); check("кладовщик не ставит скидку → 403", s == 403, s)
s, b = call("POST", "/api/auth/login", {"login": "admin", "password": "Ж" * 50}); check("пароль > 72 байт UTF-8 → 400, не 500", s == 400, s)
s, b = call("PUT", "/api/users/1/active", {}, token=adm); check("пустой JSON для /active → 400", s == 400, s)
s, b = call("PUT", "/api/users/1/role", {"role": "SELLER"}, token=adm); check("админ не меняет свою роль → 403", s == 403, s)

print("Некорректные данные")
s, b = call("POST", "/api/auth/login", raw=b"{not json", token=None); check("битый JSON → 400 (или 429 — сработал лимит входов)", s in (400, 429), s)
s, b = call("GET", "/api/products/abc", token=adm); check("id-текст → 400", s == 400, s)
s, b = call("GET", "/api/products/999999", token=adm); check("нет товара → 404", s == 404, s)
s, b = call("GET", "/api/reports/aged?years=5", token=adm); check("years=5 → 400", s == 400, s)
s, b = call("PUT", "/api/products/1/discount", {"percent": 150, "reason": "Сезонная акция"}, token=adm); check("скидка 150% → 400", s == 400, s)
s, b = call("PUT", "/api/products/1/discount", {"percent": 10, "reason": "Придуманная причина"}, token=adm); check("неизвестная причина → 400", s == 400, s)
s, prod = call("GET", "/api/products/1", token=adm); pos = prod["positions"][0]
s, b = call("POST", "/api/stock/move", {"positionId": pos["id"], "toLocationId": 3, "quantity": pos["quantity"] + 100}, token=adm); check("переместить больше, чем есть → 400", s == 400, s)
s, b = call("POST", "/api/stock/move", {"positionId": pos["id"], "toLocationId": 3, "quantity": -5}, token=adm); check("отрицательное количество → 400", s == 400, s)
s, b = call("POST", "/api/products", {"name": "<script>", "article": "X'; DROP TABLE models;--", "category": "Холодильники", "manufacturer": "Bosch",
    "manufactureDate": "2099-01-01", "warrantyMonths": 500, "priceRub": -1, "currency": "usd"}, token=adm)
check("вредный товар отклонён с ошибками по полям", s == 400 and b.get("fields"), (s, b))
check("в ответах нет трассировок", "Exception" not in json.dumps(b) and "at org." not in json.dumps(b))
s, b = call("PUT", "/api/products/1/discount", raw=b"percent=10", token=adm, ctype="application/x-www-form-urlencoded"); check("не JSON → 415", s == 415, s)

print("Изменения и откат")
s, b = call("PUT", "/api/products/1/discount", {"percent": 12.5, "reason": "Сезонная акция"}, token=adm); check("скидка назначена", s == 200 and float(b["discountPct"]) == 12.5)
s, b = call("DELETE", "/api/products/1/discount", token=adm); check("скидка снята", s == 200 and float(b["discountPct"]) == 0)
# перемещение проверяем на своём тестовом товаре — реальные остатки тест не трогает
s, t = call("POST", "/api/products", {"name": "Тестовый товар", "article": "QA-" + secrets.token_hex(3).upper(), "category": "Бытовые приборы",
    "manufacturer": "Bosch", "manufactureDate": "2025-01-10", "warrantyMonths": 12, "priceRub": 1000, "currency": "RUB",
    "discountPct": 0, "discountReason": None, "params": [], "locationId": 1, "quantity": 3}, token=adm)
check("админ создаёт тестовый товар", s == 200, (s, t))
tid = t["id"] if s == 200 else 0
if s == 200:
    tp = call("GET", f"/api/products/{t['id']}", token=adm)[1]["positions"][0]
    s, b = call("POST", "/api/stock/move", {"positionId": tp["id"], "toLocationId": 3, "quantity": 1}, token=kee)
    check("кладовщик перемещает 1 шт.", s == 200 and b["qtyShop"] == 1 and b["qtyWarehouse"] == 2, (s, b))
print("Фотографии моделей")
def img(fmt, size=(600, 450)):
    from PIL import Image
    buf = io.BytesIO(); Image.new("RGB", size, (200, 210, 230)).save(buf, fmt); return buf.getvalue()
def raw_get(path, token, headers=None):
    r = urllib.request.Request(BASE + path)
    if token: r.add_header("Authorization", "Bearer " + token)
    for k, v in (headers or {}).items(): r.add_header(k, v)
    try:
        with urllib.request.urlopen(r, context=CTX) as resp: return resp.status, resp.headers, resp.read()
    except urllib.error.HTTPError as e: return e.code, e.headers, e.read()
s, b = call("PUT", f"/api/products/{tid}/photo", raw=img("PNG"), token=adm, ctype="image/png"); check("админ загружает PNG", s == 200 and len(b.get("photo", "")) == 16, (s, b))
ver = b.get("photo") if s == 200 else None
s, h, body = raw_get(f"/api/products/{tid}/photo", sel); check("продавец получает фото (JPEG)", s == 200 and body[:3] == b"\xff\xd8\xff", s)
check("версия фото в карточке товара", call("GET", f"/api/products/{tid}", token=sel)[1].get("photo") == ver)
check("фото не изменилось → 304", raw_get(f"/api/products/{tid}/photo", sel, {"If-None-Match": '"%s"' % ver})[0] == 304)
check("без входа фото не отдаётся → 401", raw_get(f"/api/products/{tid}/photo", None)[0] == 401)
s, b = call("PUT", f"/api/products/{tid}/photo", raw=img("PNG"), token=sel, ctype="image/png"); check("продавец не меняет фото → 403", s == 403, s)
s, b = call("PUT", f"/api/products/{tid}/photo", raw=b"<?php system($_GET[c]); ?>" + b"x" * 200, token=adm, ctype="image/jpeg"); check("не картинка под видом JPEG → 400", s == 400, s)
s, b = call("PUT", f"/api/products/{tid}/photo", raw=img("PNG", (20, 20)), token=adm, ctype="image/png"); check("слишком маленькое фото → 400", s == 400, s)
try: s, b = call("PUT", f"/api/products/{tid}/photo", raw=b"\xff\xd8\xff" + os.urandom(3_300_000), token=adm, ctype="image/jpeg")
except urllib.error.URLError: s = "закрыто"  # сервер отказал по Content-Length и закрыл соединение, не дочитывая файл
check("файл больше 3 МБ отклонён", s in (400, "закрыто"), s)
s, b = call("PUT", f"/api/products/{tid}/photo", raw=b"GIF89a" + b"x" * 300, token=adm, ctype="image/gif"); check("GIF → 415", s == 415, s)
s, b = call("DELETE", f"/api/products/{tid}/photo", token=adm); check("админ удаляет фото", s == 200, s)
check("после удаления → 404", raw_get(f"/api/products/{tid}/photo", sel)[0] == 404)

print("Продажи")
if tid:
    tp = call("GET", f"/api/products/{tid}", token=adm)[1]["positions"]
    shop = next(x for x in tp if x["locationType"] == "магазин")
    s, b = call("POST", "/api/sales", {"positionId": shop["id"], "quantity": 5}, token=sel); check("продать больше, чем есть → 400", s == 400, s)
    s, b = call("POST", "/api/sales", {"positionId": shop["id"], "quantity": 1}, token=kee); check("кладовщик не продаёт → 403", s == 403, s)
    s, b = call("POST", "/api/sales", {"positionId": shop["id"], "quantity": 0}, token=sel); check("ноль штук → 400", s == 400, s)
    s, sale = call("POST", "/api/sales", {"positionId": shop["id"], "quantity": 1, "priceRub": 1, "totalRub": 1}, token=sel)
    check("продавец продаёт 1 шт. по цене сервера, а не из запроса", s == 200 and float(sale["priceRub"]) == 1000.0, (s, sale))
    check("остаток в зале уменьшился", call("GET", f"/api/products/{tid}", token=sel)[1]["qtyShop"] == 0)
    check("продажа в списке за сегодня", any(x["id"] == sale.get("id") for x in call("GET", "/api/sales?days=1", token=sel)[1]))
    check("days=500 → 400", call("GET", "/api/sales?days=500", token=sel)[0] == 400)
    s, adm_sale = call("POST", "/api/sales", {"positionId": next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"])["id"], "quantity": 1}, token=adm)
    s, b = call("POST", f"/api/sales/{adm_sale['id']}/cancel", token=kee); check("кладовщик не обращается к отмене продажи → 403", s == 403, s)
    s, b = call("POST", f"/api/sales/{adm_sale['id']}/cancel", token=sel); check("продавец не отменяет чужую продажу → 403", s == 403, s)
    s, b = call("POST", f"/api/sales/{sale['id']}/cancel", token=sel); check("продавец отменяет свою продажу", s == 200 and b["canceled"], s)
    check("отменённый товар вернулся в зал", call("GET", f"/api/products/{tid}", token=sel)[1]["qtyShop"] == 1)
    s, b = call("POST", f"/api/sales/{sale['id']}/cancel", token=adm); check("повторная отмена → 409", s == 409, s)
    s, b = call("POST", f"/api/sales/{adm_sale['id']}/cancel", token=adm); check("админ отменяет продажу", s == 200, s)
    s, b = call("POST", f"/api/sales/{adm_sale['id']}/cancel", token=sel); check("продавец не узнаёт статус чужой отменённой продажи → 403", s == 403, s)

print("Уровни доступа и складские операции")
if tid:
    wh = next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"] if x["locationType"] == "склад")
    s, b = call("POST", "/api/stock/receive", {"modelId": tid, "locationId": 1, "quantity": 4}, token=kee)
    check("кладовщик принимает 4 шт. на склад", s == 200 and b["qtyWarehouse"] == wh["quantity"] + 4, (s, b))
    s, b = call("POST", "/api/stock/receive", {"modelId": tid, "locationId": 3, "quantity": 1}, token=kee); check("приёмка в торговый зал → 400", s == 400, s)
    s, b = call("POST", "/api/stock/receive", {"modelId": tid, "locationId": 1, "quantity": 1}, token=sel); check("продавец не принимает товар → 403", s == 403, s)
    s, b = call("POST", "/api/stock/receive", {"modelId": tid, "locationId": 1, "quantity": 1}, token=man); check("менеджер не принимает товар → 403", s == 403, s)
    pos = next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"] if x["locationType"] == "склад")
    s, b = call("POST", "/api/stock/write-off", {"positionId": pos["id"], "quantity": 1, "reason": "Подарил другу"}, token=kee); check("списание с выдуманной причиной → 400", s == 400, s)
    s, b = call("POST", "/api/stock/write-off", {"positionId": pos["id"], "quantity": pos["quantity"] + 1, "reason": "Брак"}, token=kee); check("списать больше, чем есть → 400", s == 400, s)
    s, b = call("POST", "/api/stock/write-off", {"positionId": pos["id"], "quantity": 1, "reason": "Брак"}, token=sel); check("продавец не списывает → 403", s == 403, s)
    s, b = call("POST", "/api/stock/write-off", {"positionId": pos["id"], "quantity": 1, "reason": "Брак"}, token=kee); check("кладовщик списывает 1 шт. (брак)", s == 200, (s, b))
    pos = next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"] if x["id"] == pos["id"])
    s, b = call("POST", "/api/stock/adjust", {"positionId": pos["id"], "actualQuantity": pos["quantity"]}, token=kee); check("инвентаризация без изменений → 400", s == 400, s)
    s, b = call("POST", "/api/stock/adjust", {"positionId": pos["id"], "actualQuantity": pos["quantity"] - 1}, token=kee); check("инвентаризация: недостача 1 шт.", s == 200, (s, b))
    s, b = call("POST", "/api/stock/adjust", {"positionId": pos["id"], "actualQuantity": -3}, token=kee); check("отрицательный остаток → 400", s == 400, s)
    s, ops = call("GET", "/api/stock/operations?days=1", token=kee)
    mine = [o["op"] for o in ops if o.get("modelId") == tid] if s == 200 else []
    check("журнал движения: приёмка, перемещение, продажа, возврат, списание, инвентаризация",
          all(x in mine for x in ("RECEIPT", "MOVE", "SALE", "RETURN", "WRITE_OFF", "ADJUST")), mine)
    check("продавец не видит журнал движения → 403", call("GET", "/api/stock/operations", token=sel)[0] == 403)
    check("кладовщик не видит продажи → 403", call("GET", "/api/sales", token=kee)[0] == 403)
    check("кладовщик не продаёт → 403", call("POST", "/api/sales", {"positionId": pos["id"], "quantity": 1}, token=kee)[0] == 403)
    check("продавец не видит отчёты по складу → 403", call("GET", "/api/reports/categories", token=sel)[0] == 403)
    pos = next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"] if x["locationType"] == "склад")
    s, b = call("POST", "/api/stock/move", {"positionId": pos["id"], "toLocationId": 3, "quantity": 1}, token=man); check("менеджер перемещает в зал", s == 200, (s, b))
    s, b = call("PUT", f"/api/products/{tid}/discount", {"percent": 5, "reason": "Сезонная акция"}, token=head); check("руководитель назначает скидку", s == 200, s)
    s, b = call("DELETE", f"/api/products/{tid}/discount", token=head); check("руководитель снимает скидку", s == 200, s)
    check("кладовщик не назначает скидку → 403", call("PUT", f"/api/products/{tid}/discount", {"percent": 5, "reason": "Сезонная акция"}, token=kee)[0] == 403)
    s, b = call("PUT", f"/api/products/{tid}/photo", raw=img("PNG"), token=man, ctype="image/png"); check("менеджер загружает фото", s == 200, s)
    check("руководитель не меняет фото → 403", call("PUT", f"/api/products/{tid}/photo", raw=img("PNG"), token=head, ctype="image/png")[0] == 403)
    check("менеджер не удаляет товар → 403", call("DELETE", f"/api/products/{tid}", token=man)[0] == 403)
    check("руководитель видит журнал действий", call("GET", "/api/audit?days=1", token=head)[0] == 200)
    check("менеджер не видит журнал действий → 403", call("GET", "/api/audit", token=man)[0] == 403)
    check("руководитель не управляет сотрудниками → 403", call("GET", "/api/users", token=head)[0] == 403)
    shop = next(x for x in call("GET", f"/api/products/{tid}", token=adm)[1]["positions"] if x["locationType"] == "магазин")
    s, adm_sale = call("POST", "/api/sales", {"positionId": shop["id"], "quantity": 1}, token=man)
    sales_seen = call("GET", "/api/sales?days=1", token=sel)[1]
    check("продавец видит только свои продажи", all(x["id"] != adm_sale.get("id") for x in sales_seen), len(sales_seen))
    s, b = call("POST", f"/api/sales/{adm_sale['id']}/cancel", token=head); check("руководитель оформляет возврат", s == 200, s)

import datetime, re, subprocess
today = datetime.date.today()
def years_back(d, n):
    try: return d.replace(year=d.year - n)
    except ValueError: return d.replace(year=d.year - n, day=28)  # 29 февраля → 28-е, как в PostgreSQL
def iso(d): return d.isoformat()

print("Скидка с периодом действия (ТЗ 5.1.3)")
if tid:
    s, b = call("PUT", f"/api/products/{tid}/discount", {"percent": 15, "reason": "Сезонная акция",
        "dateFrom": iso(today + datetime.timedelta(10)), "dateTo": iso(today + datetime.timedelta(20))}, token=adm)
    nd = b.get("nextDiscount") if s == 200 else None
    check("скидка в будущем: сейчас не действует, видна как запланированная",
          s == 200 and float(b["discountPct"]) == 0 and nd and float(nd["percent"]) == 15 and nd["from"] == iso(today + datetime.timedelta(10)), (s, b))
    s, b = call("PUT", f"/api/products/{tid}/discount", {"percent": 5, "reason": "Сезонная акция", "dateFrom": iso(today - datetime.timedelta(1))}, token=adm)
    check("скидка с прошедшей даты → 400", s == 400, s)
    s, b = call("PUT", f"/api/products/{tid}/discount", {"percent": 5, "reason": "Сезонная акция",
        "dateFrom": iso(today + datetime.timedelta(5)), "dateTo": iso(today + datetime.timedelta(2))}, token=adm)
    check("«по» раньше «с» → 400", s == 400, s)
    s, b = call("PUT", f"/api/products/{tid}/discount", {"percent": 10, "reason": "Сезонная акция", "dateTo": iso(today + datetime.timedelta(5))}, token=head)
    check("скидка с сегодня по дату: действует, срок виден, запланированная заменена",
          s == 200 and float(b["discountPct"]) == 10 and b["discountTo"] == iso(today + datetime.timedelta(5)) and b["discountFrom"] == iso(today)
          and b.get("nextDiscount") is None, (s, b))
    s, b = call("DELETE", f"/api/products/{tid}/discount", token=adm)
    check("скидка снята вместе с запланированными", s == 200 and float(b["discountPct"]) == 0 and b.get("nextDiscount") is None, (s, b))

print("Курсы валют (ТЗ 5.10.2)")
check("продавец не меняет курс → 403", call("PUT", "/api/currencies/USD", {"rateRub": 90}, token=sel)[0] == 403)
check("менеджер не меняет курс → 403", call("PUT", "/api/currencies/USD", {"rateRub": 90}, token=man)[0] == 403)
check("курс рубля не меняется → 400", call("PUT", "/api/currencies/RUB", {"rateRub": 2}, token=adm)[0] == 400)
check("отрицательный курс → 400", call("PUT", "/api/currencies/USD", {"rateRub": -5}, token=adm)[0] == 400)
check("курс с 5 знаками после запятой → 400", call("PUT", "/api/currencies/USD", {"rateRub": 90.12345}, token=adm)[0] == 400)
check("несуществующая валюта → 404", call("PUT", "/api/currencies/XYZ", {"rateRub": 10}, token=adm)[0] == 404)
s, b = call("PUT", "/api/currencies/USD", {"rateRub": 90.1234}, token=adm)
check("администратор меняет курс USD", s == 200 and float(b["rateRub"]) == 90.1234 and b["updatedOn"] == iso(today), (s, b))
cur = {c["code"]: c for c in call("GET", "/api/dictionaries", token=sel)[1]["currencies"]}
check("новый курс виден в справочнике", float(cur["USD"]["rateRub"]) == 90.1234)
from decimal import Decimal, ROUND_HALF_UP
usd = next(p for p in call("GET", "/api/products", token=sel)[1] if p["currency"] == "USD")
expect = (Decimal(str(usd["priceRub"])) / Decimal("90.1234")).quantize(Decimal("0.01"), ROUND_HALF_UP)
check("цена в валюте пересчитана по новому курсу (ТЗ 5.4.4)", Decimal(str(usd["priceCurrency"])) == expect, (usd["priceRub"], usd["priceCurrency"], expect))

print("Сроки хранения: ровно 1 год и ровно 2 года (ТЗ 5.8.2)")
m = re.search(r"//([^:/]+):(\d+)/([^?]+)", os.environ.get("DB_URL", ""))
if tid and m and os.environ.get("DB_PASSWORD"):
    art = call("GET", f"/api/products/{tid}", token=adm)[1]["article"]
    dates = {"ровно 1 год": years_back(today, 1), "1 год и 1 день": years_back(today, 1) - datetime.timedelta(1),
             "ровно 2 года": years_back(today, 2), "2 года и 1 день": years_back(today, 2) - datetime.timedelta(1)}
    values = ", ".join(f"((SELECT id FROM batches WHERE model_id = {int(tid)} LIMIT 1), 1, DATE '{iso(d)}', 1)" for d in dates.values())
    env = dict(os.environ, PGPASSWORD=os.environ["DB_PASSWORD"], PGOPTIONS="-c search_path=project")
    r = subprocess.run(["psql", "-q", "-v", "ON_ERROR_STOP=1", f"host={m[1]} port={m[2]} dbname={m[3]} user={os.environ['DB_USER']}",
                        "-c", f"INSERT INTO stock_positions(batch_id, location_id, arrival_date, quantity) VALUES {values}"], env=env, capture_output=True, text=True)
    check("тестовые партии с граничными датами добавлены", r.returncode == 0, r.stderr[:200])
    one = {x["arrivalDate"] for x in call("GET", "/api/reports/aged?years=1", token=kee)[1] if x["article"] == art}
    two = {x["arrivalDate"] for x in call("GET", "/api/reports/aged?years=2", token=kee)[1] if x["article"] == art}
    check("ровно 1 год — ещё не «более 1 года»", iso(dates["ровно 1 год"]) not in one and iso(dates["ровно 1 год"]) not in two, (one, two))
    check("1 год и 1 день — «более 1 года»", iso(dates["1 год и 1 день"]) in one, one)
    check("ровно 2 года — «более 1 года», но не «более 2 лет»", iso(dates["ровно 2 года"]) in one and iso(dates["ровно 2 года"]) not in two, (one, two))
    check("2 года и 1 день — «более 2 лет» и не в «более 1 года»", iso(dates["2 года и 1 день"]) in two and iso(dates["2 года и 1 день"]) not in one, (one, two))
else:
    print("  — пропущено: нет доступа к базе (запускайте через scripts/run_tests.sh)")

if tid: s, b = call("DELETE", f"/api/products/{tid}", token=adm); check("тестовый товар удалён вместе с фото", s == 200, s)

s, b = call("POST", "/api/auth/logout", token=sel); check("выход", s == 200)
check("токен после выхода не работает", call("GET", "/api/products", token=sel)[0] == 401)

for uid in qa_ids: call("DELETE", f"/api/users/{uid}", token=adm)

print(f"\nИтого: {ok} пройдено, {fail} не пройдено")
