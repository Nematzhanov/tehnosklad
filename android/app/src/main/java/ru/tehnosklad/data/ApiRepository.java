package ru.tehnosklad.data;

import android.content.Context;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.tehnosklad.data.Model.*;

/**
 * Источник данных — сервер ТехноСклад (Spring Boot) → PostgreSQL. Приложение к базе напрямую не обращается.
 * Сетевые методы вызываются только из фонового потока (MainActivity.task); загруженные данные хранятся
 * неизменяемым «снимком», который целиком заменяется после каждого обновления, — экран всегда видит
 * согласованные данные и не ждёт сеть.
 */
public class ApiRepository implements Repository {
    private volatile String base;
    private volatile String token;
    private volatile User me;
    private volatile Snapshot data = new Snapshot();

    /** Все загруженные с сервера данные. После создания не меняется. */
    private static final class Snapshot {
        List<Location> locations = List.of();
        Map<String, String> makers = Map.of();
        List<Currency> currencies = List.of();
        List<Product> products = List.of();
        List<Batch> batches = List.of();
        List<User> users = List.of();
        List<Sale> today = List.of();
    }

    public ApiRepository(Context c, String baseUrl) {
        Tls.init(c);
        this.base = baseUrl;
    }

    public String base() { return base; }

    /** Сменить сервер: прежний сеанс к новому серверу не относится. */
    public void setBase(String baseUrl) {
        if (baseUrl != null && baseUrl.equals(base)) return;
        this.base = baseUrl;
        token = null;
    }

    public boolean signedIn() { return token != null; }

    /** Ошибка от сервера с понятным пользователю сообщением. */
    public static class ApiError extends IllegalArgumentException {
        public final int status;
        public ApiError(int status, String msg) { super(msg); this.status = status; }
        /** Сеанс истёк или завершён администратором — нужно войти заново. */
        public boolean sessionLost() { return status == 401; }
    }

    // ---------------------------------------------------------------- HTTP
    private static void notOnMainThread() {
        if (Looper.myLooper() == Looper.getMainLooper())
            throw new IllegalStateException("Сетевой запрос из главного потока — используйте MainActivity.task()");
    }

    private HttpURLConnection open(String method, String path) throws java.io.IOException {
        notOnMainThread();
        if (base == null) throw new ApiError(0, "Сервер ещё не найден");
        HttpURLConnection c = Tls.open(base + path, 5000, 15000);
        c.setRequestMethod(method);
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        return c;
    }

    private Object call(String method, String path, Object body) {
        HttpURLConnection c = null;
        try {
            c = open(method, path);
            c.setRequestProperty("Accept", "application/json");
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            String text = read(code < 400 ? c.getInputStream() : c.getErrorStream());
            if (code >= 400) throw error(code, text, path);
            if (text.isEmpty()) return null;
            return text.trim().startsWith("[") ? new JSONArray(text) : new JSONObject(text);
        } catch (ApiError e) {
            throw e;
        } catch (java.net.SocketTimeoutException e) {
            throw new ApiError(0, "Сервер не ответил");
        } catch (java.io.IOException e) {
            throw new ApiError(0, "Нет связи с сервером");
        } catch (org.json.JSONException e) {
            throw new ApiError(0, "Сервер вернул неожиданные данные");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private ApiError error(int code, String text, String path) {
        String msg = "Ошибка сервера (" + code + ")";
        try {
            JSONObject e = new JSONObject(text);
            msg = e.optString("message", msg);
            JSONObject f = e.optJSONObject("fields");
            if (f != null && f.length() > 0) msg = msg + ": " + f.getString(f.keys().next());
        } catch (Exception ignore) { }
        if (code == 401 && token != null && !path.startsWith("/api/auth/login")) msg = "Сеанс завершён. Войдите заново";
        if (code == 429) msg = "Слишком много попыток. Подождите минуту";
        return new ApiError(code, msg);
    }

    private static String read(InputStream in) throws java.io.IOException {
        return in == null ? "" : new String(readBytes(in, Integer.MAX_VALUE), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(InputStream in, int limit) throws java.io.IOException {
        try (InputStream s = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) != -1) {
                if (n == 0) continue;
                b.write(buf, 0, n);
                if (b.size() > limit) throw new java.io.IOException("too large");
            }
            return b.toByteArray();
        }
    }

    // ---------------------------------------------------------------- загрузка
    @Override
    public void refresh() {
        JSONObject d = (JSONObject) call("GET", "/api/dictionaries", null);
        JSONArray ps = (JSONArray) call("GET", "/api/products", null);
        JSONArray us = me != null && me.isAdmin() ? (JSONArray) call("GET", "/api/users", null) : null;
        JSONArray sl = me != null && me.canSeeSales() ? (JSONArray) call("GET", "/api/sales?days=1", null) : new JSONArray();
        try {
            Snapshot s = new Snapshot();
            List<Location> locs = new ArrayList<>();
            JSONArray l = d.getJSONArray("locations");
            for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); locs.add(new Location(o.getInt("id"), o.getString("name"), o.getString("type"))); }
            Map<String, String> makers = new LinkedHashMap<>();
            JSONArray m = d.getJSONArray("manufacturers");
            for (int i = 0; i < m.length(); i++) makers.put(m.getJSONObject(i).getString("name"), m.getJSONObject(i).getString("country"));
            JSONArray cu = d.getJSONArray("currencies");
            List<Currency> currencies = new ArrayList<>();
            for (int i = 0; i < cu.length(); i++) {
                JSONObject c = cu.getJSONObject(i);
                currencies.add(new Currency(c.getString("code"), c.optString("name", c.getString("code")), c.getDouble("rateRub"), date(c, "updatedOn")));
            }

            List<Product> products = new ArrayList<>();
            List<Batch> batches = new ArrayList<>();
            for (int i = 0; i < ps.length(); i++) {
                JSONObject o = ps.getJSONObject(i);
                Product p = new Product();
                p.id = o.getInt("id");
                p.model = o.getString("article");
                p.name = o.getString("name");
                p.category = o.getString("category");
                p.manufacturer = o.getString("manufacturer");
                p.country = o.getString("country");
                p.manufactureDate = o.isNull("manufactureDate") ? LocalDate.now() : LocalDate.parse(o.getString("manufactureDate"));
                p.warrantyMonths = o.getInt("warrantyMonths");
                p.priceRub = o.optDouble("priceRub", 0);
                p.currency = o.optString("currency", "RUB");
                p.priceCurrency = o.optDouble("priceCurrency", 0);
                p.discountPct = o.optDouble("discountPct", 0);
                p.discountReason = o.isNull("discountReason") ? null : o.getString("discountReason");
                p.photo = o.isNull("photo") ? null : o.getString("photo");
                p.discountFrom = date(o, "discountFrom");
                p.discountTo = date(o, "discountTo");
                JSONObject nd = o.optJSONObject("nextDiscount");
                if (nd != null) {
                    p.nextPct = nd.getDouble("percent");
                    p.nextReason = nd.isNull("reason") ? null : nd.getString("reason");
                    p.nextFrom = date(nd, "from");
                    p.nextTo = date(nd, "to");
                }
                JSONArray pr = o.getJSONArray("params");
                for (int k = 0; k < pr.length(); k++) p.params.add(new Param(pr.getJSONObject(k).getString("name"), pr.getJSONObject(k).getString("value")));
                products.add(p);
                JSONArray pos = o.getJSONArray("positions");
                for (int k = 0; k < pos.length(); k++) {
                    JSONObject x = pos.getJSONObject(k);
                    Batch b = new Batch();
                    b.id = x.getInt("id");
                    b.product = p;
                    b.location = locationByName(locs, x.getString("location"));
                    b.quantity = x.getInt("quantity");
                    b.arrivalDate = LocalDate.parse(x.getString("arrivalDate"));
                    batches.add(b);
                }
            }
            List<User> users = new ArrayList<>();
            if (us != null) for (int i = 0; i < us.length(); i++) users.add(user(us.getJSONObject(i)));

            s.locations = Collections.unmodifiableList(locs);
            s.makers = Collections.unmodifiableMap(makers);
            s.currencies = Collections.unmodifiableList(currencies);
            s.products = Collections.unmodifiableList(products);
            s.batches = Collections.unmodifiableList(batches);
            s.users = Collections.unmodifiableList(users);
            s.today = Collections.unmodifiableList(parseSales(sl));
            data = s;
        } catch (Exception e) {
            throw new ApiError(0, "Сервер вернул неожиданные данные");
        }
    }

    private static Location locationByName(List<Location> locs, String n) {
        for (Location l : locs) if (l.name.equals(n)) return l;
        return new Location(0, n, Model.WAREHOUSE);
    }

    private static final DateTimeFormatter SEEN = DateTimeFormatter.ofPattern("dd.MM.yyyy в HH:mm");

    private User user(JSONObject o) throws Exception {
        String seen = "входов не было";
        if (!o.isNull("lastSeen")) seen = "вход " + LocalDateTime.parse(o.getString("lastSeen")).format(SEEN);
        User u = new User(o.getInt("id"), o.getString("fullName"), o.getString("login"), Role.valueOf(o.getString("role")), seen);
        u.active = o.getBoolean("active");
        return u;
    }

    // ---------------------------------------------------------------- справочники
    @Override public List<Location> locations() { return data.locations; }
    @Override public List<String> manufacturers() { return new ArrayList<>(data.makers.keySet()); }
    @Override public String countryOf(String m) { return data.makers.getOrDefault(m, ""); }
    @Override public List<Currency> currencies() { return data.currencies; }

    @Override public void setRate(String code, double rate) {
        try { call("PUT", "/api/currencies/" + code, new JSONObject().put("rateRub", rate)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    private static LocalDate date(JSONObject o, String key) {
        return o.isNull(key) || o.optString(key).isEmpty() ? null : LocalDate.parse(o.optString(key));
    }

    // ---------------------------------------------------------------- товары
    @Override public List<Product> products() { return new ArrayList<>(data.products); }
    @Override public Product product(String model) { for (Product p : data.products) if (p.model.equals(model)) return p; return null; }
    @Override public Product productById(int id) { for (Product p : data.products) if (p.id == id) return p; return null; }
    @Override public List<Batch> batches() { return data.batches; }

    @Override public List<Batch> batchesOf(Product p) {
        List<Batch> r = new ArrayList<>();
        for (Batch b : data.batches) if (b.product.id == p.id && b.quantity > 0) r.add(b);
        return r;
    }

    @Override public int quantity(Product p, String type) {
        int s = 0;
        for (Batch b : data.batches) if (b.product.id == p.id && (type == null || type.equals(b.location.type))) s += b.quantity;
        return s;
    }

    @Override
    public String saveProduct(Product p, String oldModel, Location firstLocation, int firstQuantity) {
        try {
            JSONObject b = new JSONObject();
            b.put("name", p.name).put("article", p.model).put("category", p.category).put("manufacturer", p.manufacturer)
                    .put("manufactureDate", p.manufactureDate.toString()).put("warrantyMonths", p.warrantyMonths)
                    .put("priceRub", p.priceRub).put("currency", p.currency).put("discountPct", p.discountPct)
                    .put("discountReason", p.discountReason == null ? JSONObject.NULL : p.discountReason);
            JSONArray params = new JSONArray();
            for (Param x : p.params) params.put(new JSONObject().put("name", x.name).put("value", x.value));
            b.put("params", params);
            if (oldModel == null) {
                b.put("locationId", firstLocation.id).put("quantity", firstQuantity);
                JSONObject r = (JSONObject) call("POST", "/api/products", b);
                p.id = r.getInt("id");
            } else {
                call("PUT", "/api/products/" + p.id, b);
            }
            refresh();
            return null;
        } catch (ApiError e) {
            if (e.sessionLost()) throw e;
            return e.getMessage();
        } catch (org.json.JSONException e) {
            return "Не удалось сохранить товар";
        }
    }

    @Override public void deleteProduct(Product p) { call("DELETE", "/api/products/" + p.id, null); refresh(); }

    @Override
    public void setDiscount(Product p, double pct, String reason, LocalDate from, LocalDate to) {
        try {
            if (pct <= 0) call("DELETE", "/api/products/" + p.id + "/discount", null);
            else call("PUT", "/api/products/" + p.id + "/discount", new JSONObject().put("percent", pct).put("reason", reason)
                    .put("dateFrom", from == null ? JSONObject.NULL : from.toString()).put("dateTo", to == null ? JSONObject.NULL : to.toString()));
        } catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override
    public String move(Batch from, Location to, int n) {
        if (n <= 0 || n > from.quantity) return "Введите число от 1 до " + from.quantity;
        try {
            call("POST", "/api/stock/move", new JSONObject().put("positionId", from.id).put("toLocationId", to.id).put("quantity", n));
            refresh();
            return null;
        } catch (ApiError e) {
            if (e.sessionLost()) throw e;
            return e.getMessage();
        } catch (org.json.JSONException e) {
            return "Ошибка запроса";
        }
    }

    // ---------------------------------------------------------------- продажи
    @Override public void sell(Batch from, int n) {
        try { call("POST", "/api/sales", new JSONObject().put("positionId", from.id).put("quantity", n)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public List<Sale> sales(int days) {
        try { return parseSales((JSONArray) call("GET", "/api/sales?days=" + days, null)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Сервер вернул неожиданные данные"); }
    }

    @Override public List<Sale> todaySales() { return data.today; }

    @Override public void cancelSale(Sale s) { call("POST", "/api/sales/" + s.id + "/cancel", null); refresh(); }

    private static List<Sale> parseSales(JSONArray a) throws org.json.JSONException {
        List<Sale> r = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Sale s = new Sale();
            s.id = o.getInt("id");
            s.modelId = o.isNull("modelId") ? null : o.getInt("modelId");
            s.article = o.getString("article");
            s.product = o.getString("product");
            s.location = o.getString("location");
            s.quantity = o.getInt("quantity");
            s.price = o.getDouble("priceRub");
            s.discountPct = o.optDouble("discountPct", 0);
            s.total = o.getDouble("totalRub");
            s.seller = o.isNull("seller") ? "—" : o.getString("seller");
            s.soldAt = java.time.OffsetDateTime.parse(o.getString("soldAt")).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
            s.canceled = o.getBoolean("canceled");
            s.canCancel = o.getBoolean("canCancel");
            r.add(s);
        }
        return r;
    }

    // ---------------------------------------------------------------- склад
    @Override public void receive(Product p, Location to, int n) {
        try { call("POST", "/api/stock/receive", new JSONObject().put("modelId", p.id).put("locationId", to.id).put("quantity", n)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public void writeOff(Batch b, int n, String reason) {
        try { call("POST", "/api/stock/write-off", new JSONObject().put("positionId", b.id).put("quantity", n).put("reason", reason)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public void adjust(Batch b, int actual) {
        try { call("POST", "/api/stock/adjust", new JSONObject().put("positionId", b.id).put("actualQuantity", actual)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public List<Operation> operations(int days) {
        try {
            JSONArray a = (JSONArray) call("GET", "/api/stock/operations?days=" + days, null);
            List<Operation> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Operation x = new Operation();
                x.op = o.getString("op");
                x.modelId = o.isNull("modelId") ? null : o.getInt("modelId");
                x.article = o.getString("article");
                x.product = o.getString("product");
                x.from = o.isNull("from") ? null : o.getString("from");
                x.to = o.isNull("to") ? null : o.getString("to");
                x.quantity = o.getInt("quantity");
                x.reason = o.isNull("reason") ? null : o.getString("reason");
                x.user = o.isNull("user") ? "—" : o.getString("user");
                x.at = local(o.getString("at"));
                r.add(x);
            }
            return r;
        } catch (org.json.JSONException e) { throw new ApiError(0, "Сервер вернул неожиданные данные"); }
    }

    /** Сервер выполняет SELECT * FROM fn_aged_stock(years). */
    @Override public List<AgedRow> agedStock(int years) {
        try {
            JSONArray a = (JSONArray) call("GET", "/api/reports/aged?years=" + years, null);
            List<AgedRow> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                AgedRow x = new AgedRow();
                x.article = o.getString("article");
                x.product = o.getString("product");
                x.category = o.getString("category");
                x.location = o.getString("location");
                x.arrivalDate = LocalDate.parse(o.getString("arrivalDate"));
                x.days = o.getLong("daysInStock");
                x.quantity = o.getInt("quantity");
                x.total = o.getDouble("total");
                r.add(x);
            }
            return r;
        } catch (org.json.JSONException e) { throw new ApiError(0, "Сервер вернул неожиданные данные"); }
    }

    /** Сервер выполняет SELECT * FROM fn_stock_by_category(). */
    @Override public List<CategoryRow> stockByCategory() {
        try {
            JSONArray a = (JSONArray) call("GET", "/api/reports/categories", null);
            List<CategoryRow> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                CategoryRow x = new CategoryRow();
                x.category = o.getString("category");
                x.models = o.getInt("models");
                x.warehouseQty = o.getInt("qtyWarehouse");
                x.shopQty = o.getInt("qtyShop");
                x.total = o.getDouble("total");
                r.add(x);
            }
            return r;
        } catch (org.json.JSONException e) { throw new ApiError(0, "Сервер вернул неожиданные данные"); }
    }

    @Override public List<AuditEntry> audit(int days) {
        try {
            JSONArray a = (JSONArray) call("GET", "/api/audit?days=" + days, null);
            List<AuditEntry> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                AuditEntry x = new AuditEntry();
                x.user = o.isNull("user") ? "—" : o.getString("user");
                x.action = o.getString("action");
                x.details = o.isNull("details") ? null : o.getString("details");
                x.at = local(o.getString("at"));
                r.add(x);
            }
            return r;
        } catch (org.json.JSONException e) { throw new ApiError(0, "Сервер вернул неожиданные данные"); }
    }

    private static LocalDateTime local(String iso) {
        return java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    // ---------------------------------------------------------------- фотографии
    /** Скачать фото модели (JPEG). null — фото на сервере нет. */
    public byte[] downloadPhoto(int modelId) {
        HttpURLConnection c = null;
        try {
            c = open("GET", "/api/products/" + modelId + "/photo");
            c.setRequestProperty("Accept", "image/jpeg");
            int code = c.getResponseCode();
            if (code == 404) return null;
            if (code != 200) throw error(code, read(c.getErrorStream()), "photo");
            return readBytes(c.getInputStream(), 4 * 1024 * 1024);
        } catch (ApiError e) {
            throw e;
        } catch (Exception e) {
            throw new ApiError(0, "Фото не загрузилось");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    @Override
    public void setPhoto(Product p, byte[] jpeg) {
        HttpURLConnection c = null;
        try {
            c = open("PUT", "/api/products/" + p.id + "/photo");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(jpeg.length);
            c.setRequestProperty("Content-Type", "image/jpeg");
            c.setRequestProperty("Accept", "application/json");
            try (OutputStream o = c.getOutputStream()) { o.write(jpeg); }
            int code = c.getResponseCode();
            String text = read(code < 400 ? c.getInputStream() : c.getErrorStream());
            if (code >= 400) throw error(code, text, "photo");
        } catch (ApiError e) {
            throw e;
        } catch (Exception e) {
            throw new ApiError(0, "Не удалось отправить фото. Проверьте связь с сервером");
        } finally {
            if (c != null) c.disconnect();
        }
        refresh();
    }

    @Override public void deletePhoto(Product p) { call("DELETE", "/api/products/" + p.id + "/photo", null); refresh(); }

    // ---------------------------------------------------------------- пользователи
    @Override public List<User> users() { return data.users; }

    @Override
    public User login(String login, String password) {
        try {
            token = null;
            JSONObject r = (JSONObject) call("POST", "/api/auth/login", new JSONObject().put("login", login).put("password", password));
            token = r.getString("token");
            JSONObject u = r.getJSONObject("user");
            User m = new User(u.getInt("id"), u.getString("fullName"), u.getString("login"), Role.valueOf(u.getString("role")), "сейчас в сети");
            m.mustChangePassword = u.optBoolean("mustChangePassword");
            me = m;
            // пока действует временный пароль, сервер запрещает рабочие запросы — загрузим данные сразу после смены пароля
            if (!m.mustChangePassword) refresh();
            return m;
        } catch (ApiError e) {
            throw e;
        } catch (Exception e) {
            throw new ApiError(0, "Не удалось войти");
        }
    }

    @Override
    public void logout() {
        try { if (token != null) call("POST", "/api/auth/logout", null); } catch (Exception ignore) { }
        token = null; me = null;
        data = new Snapshot();
    }

    @Override public void changePassword(String oldPassword, String newPassword) {
        try { call("POST", "/api/auth/password", new JSONObject().put("oldPassword", oldPassword).put("newPassword", newPassword)); }
        catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        if (me != null) me.mustChangePassword = false;
        refresh();
    }

    @Override public void setRole(User u, Role r) {
        try { call("PUT", "/api/users/" + u.id + "/role", new JSONObject().put("role", r.name())); } catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public void setActive(User u, boolean a) {
        try { call("PUT", "/api/users/" + u.id + "/active", new JSONObject().put("active", a)); } catch (org.json.JSONException e) { throw new ApiError(0, "Ошибка запроса"); }
        refresh();
    }

    @Override public void logoutAll(User u) { call("POST", "/api/users/" + u.id + "/logout-all", null); }

    @Override public String resetPassword(User u) {
        JSONObject r = (JSONObject) call("POST", "/api/users/" + u.id + "/reset-password", null);
        return r.optString("temporaryPassword");
    }

    private volatile String lastTempPassword;
    public String takeTempPassword() { String p = lastTempPassword; lastTempPassword = null; return p; }

    @Override public String addUser(String name, String login, Role role) {
        try {
            JSONObject r = (JSONObject) call("POST", "/api/users", new JSONObject().put("fullName", name).put("login", login).put("role", role.name()));
            lastTempPassword = r.optString("temporaryPassword");
            refresh();
            return null;
        } catch (ApiError e) {
            if (e.sessionLost()) throw e;
            return e.getMessage();
        } catch (org.json.JSONException e) {
            return "Ошибка запроса";
        }
    }

    @Override public void deleteUser(User u) { call("DELETE", "/api/users/" + u.id, null); refresh(); }
}
