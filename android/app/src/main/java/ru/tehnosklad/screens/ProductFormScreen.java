package ru.tehnosklad.screens;

import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Location;
import ru.tehnosklad.data.Model.Param;
import ru.tehnosklad.data.Model.Product;
import ru.tehnosklad.ui.Ui;

/** Добавление нового изделия с первой партией или изменение существующего. */
public class ProductFormScreen extends Screen {
    private final Product edit;
    private Ui.Field name, model, warranty, date, price, qty, disc, params;
    private Ui.Picker cat, maker, cur, loc, reason;

    public ProductFormScreen(Product edit) { this.edit = edit; }

    @Override
    public View build() {
        LinearLayout b = Ui.col(app);
        LinearLayout bar = Ui.row(app);
        bar.setPadding(Ui.dp(app, 4), Ui.dp(app, 4), Ui.dp(app, 8), Ui.dp(app, 4));
        bar.addView(iconButton("close", "Закрыть", v -> app.back()));
        bar.addView(Ui.fit(Ui.text(app, edit == null ? "Новый товар" : "Изменить товар", 22, Ui.TEXT, true), 16), Ui.weight(1));
        TextView save = Ui.button(app, "Сохранить", null, Ui.Kind.TEXT, v -> save());
        bar.addView(save);
        b.addView(bar);

        LinearLayout f = Ui.col(app);
        f.setPadding(Ui.dp(app, 16), Ui.dp(app, 8), Ui.dp(app, 16), 0);
        Product p = edit;
        List<String> makers = app.repo.manufacturers();
        String[] mk = new String[makers.size()];
        for (int i = 0; i < mk.length; i++) mk[i] = makers.get(i) + " (" + app.repo.countryOf(makers.get(i)) + ")";

        name = new Ui.Field(app, "Наименование *", p == null ? "" : p.name, "Например: Холодильник двухкамерный", null, Ui.Field.plain());
        model = new Ui.Field(app, "Модель *", p == null ? "" : p.model, "KGN39VI25R", null, InputType.TYPE_CLASS_TEXT);
        warranty = new Ui.Field(app, "Гарантия, мес. *", p == null ? "24" : String.valueOf(p.warrantyMonths), null, null, InputType.TYPE_CLASS_NUMBER);
        cat = new Ui.Picker(app, "Назначение *", Model.CATEGORIES, p == null ? 0 : Math.max(0, Arrays.asList(Model.CATEGORIES).indexOf(p.category)), null);
        maker = new Ui.Picker(app, "Изготовитель *", mk, p == null ? 0 : Math.max(0, makers.indexOf(p.manufacturer)), null);
        date = new Ui.Field(app, "Дата изготовления *", p == null ? Ui.date(LocalDate.now()) : Ui.date(p.manufactureDate), "ДД.ММ.ГГГГ", null, InputType.TYPE_CLASS_DATETIME);
        // дата выбирается в календаре — так её не введёшь в неверном формате
        date.edit.setFocusable(false);
        date.edit.setOnClickListener(v -> pickDate());
        price = new Ui.Field(app, "Цена, ₽ *", p == null ? "" : Ui.num(p.priceRub, 2).replaceAll("[\\s\\u00A0\\u202F]+", ""), null, null, Ui.Field.number());
        cur = new Ui.Picker(app, "Валюта", Model.CURRENCIES, p == null ? 0 : Math.max(0, Arrays.asList(Model.CURRENCIES).indexOf(p.currency)), null);
        disc = new Ui.Field(app, "Скидка, %", p == null || !p.hasDiscount() ? "" : Ui.num(p.discountPct, 1), "0", null, Ui.Field.number());
        String[] rs = new String[Model.DISCOUNT_REASONS.length + 1];
        rs[0] = "—";
        System.arraycopy(Model.DISCOUNT_REASONS, 0, rs, 1, Model.DISCOUNT_REASONS.length);
        reason = new Ui.Picker(app, "Причина скидки", rs, p == null || p.discountReason == null ? 0 : 1 + Math.max(0, Arrays.asList(Model.DISCOUNT_REASONS).indexOf(p.discountReason)), null);
        StringBuilder ps = new StringBuilder();
        if (p != null) for (Param x : p.params) { if (ps.length() > 0) ps.append("; "); ps.append(x.name).append(": ").append(x.value); }
        params = new Ui.Field(app, "Технические параметры", ps.toString(), "Общий объём: 368 л; Класс: A++",
                null, Ui.Field.plain());

        f.addView(name.view, Ui.matchW());
        f.addView(pair(model.view, warranty.view));
        add(f, cat.view); add(f, maker.view);
        f.addView(pair(date.view, price.view));
        if (p == null) {
            List<Location> ls = app.repo.locations();
            String[] ln = new String[ls.size()];
            for (int i = 0; i < ln.length; i++) ln[i] = ls.get(i).name;
            loc = new Ui.Picker(app, "Место хранения *", ln, 0, null);
            qty = new Ui.Field(app, "Количество *", "1", null, null, InputType.TYPE_CLASS_NUMBER);
            add(f, loc.view);
            add(f, qty.view);
        }
        // причина скидки — во всю ширину: в половине строки длинная причина обрезалась и поле выходило выше соседнего
        f.addView(pair(cur.view, disc.view));
        add(f, reason.view);
        add(f, params.view);
        f.addView(Ui.margins(Ui.button(app, edit == null ? "Добавить товар" : "Сохранить изменения", null, Ui.Kind.PRIMARY, v -> save()), app, 0, 20, 0, 0));
        b.addView(f);
        return page(b, false);
    }

    private void pickDate() {
        LocalDate d;
        try { d = LocalDate.parse(date.value(), Ui.DATE); } catch (DateTimeParseException e) { d = LocalDate.now(); }
        android.app.DatePickerDialog dp = new android.app.DatePickerDialog(app, (v, y, m, day) -> {
            date.edit.setText(Ui.date(LocalDate.of(y, m + 1, day)));
            date.error(null);
        }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
        dp.getDatePicker().setMaxDate(System.currentTimeMillis());
        dp.show();
    }

    private void add(LinearLayout f, View v) { f.addView(Ui.margins(v, app, 0, 14, 0, 0)); }

    private View pair(View a, View c) {
        LinearLayout r = Ui.row(app);
        r.setGravity(android.view.Gravity.TOP);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.space(app, 0), new LinearLayout.LayoutParams(Ui.dp(app, 12), 1));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        return Ui.margins(r, app, 0, 14, 0, 0);
    }

    private void save() {
        Ui.Field[] all = {name, model, warranty, date, price, disc};
        for (Ui.Field x : all) x.error(null);
        if (qty != null) qty.error(null);
        boolean ok = true;
        if (name.value().isEmpty()) { name.error("Обязательное поле"); ok = false; }
        if (model.value().isEmpty()) { model.error("Обязательное поле"); ok = false; }
        int w = parseInt(warranty.value());
        if (w < 0 || w > 120) { warranty.error("От 0 до 120"); ok = false; }
        LocalDate d = null;
        try { d = LocalDate.parse(date.value(), Ui.DATE); if (d.isAfter(LocalDate.now())) { date.error("Не позже сегодняшнего дня"); ok = false; } }
        catch (DateTimeParseException e) { date.error("Формат ДД.ММ.ГГГГ"); ok = false; }
        double pr = parseD(price.value());
        if (pr <= 0) { price.error("Больше нуля"); ok = false; }
        double ds = disc.value().isEmpty() ? 0 : parseD(disc.value());
        if (ds < 0 || ds >= 100) { disc.error("От 0 до 99"); ok = false; }
        if (ds > 0 && reason.index == 0) { disc.error("Укажите причину"); ok = false; }
        int q = qty == null ? 0 : parseInt(qty.value());
        if (qty != null && q <= 0) { qty.error("Целое больше нуля"); ok = false; }
        if (!ok) { app.toast("Проверьте выделенные поля"); return; }

        // изменения собираются в копию: товар на экране не меняется, пока сервер не подтвердит сохранение
        Product p = new Product();
        if (edit != null) p.id = edit.id;
        String old = edit == null ? null : edit.model;
        p.name = name.value();
        p.model = model.value();
        p.category = cat.value();
        p.manufacturer = app.repo.manufacturers().get(maker.index);
        p.manufactureDate = d;
        p.warrantyMonths = w;
        p.priceRub = pr;
        p.currency = cur.value();
        p.discountPct = ds;
        p.discountReason = ds > 0 ? reason.value() : null;
        p.params.clear();
        for (String part : params.value().split(";")) {
            String[] kv = part.split(":", 2);
            if (kv[0].trim().isEmpty()) continue;
            String val = kv.length > 1 ? kv[1].trim() : "";
            p.params.add(new Param(kv[0].trim(), val.isEmpty() ? "—" : val));
        }
        Model.Location first = loc == null ? null : app.repo.locations().get(loc.index);
        int fq = q;
        app.task("Сохраняем…", () -> app.repo.saveProduct(p, old, first, fq), err -> {
            if (err != null) { (err.toLowerCase().contains("модел") || err.toLowerCase().contains("артикул") ? model : name).error(err); app.toast(err); return; }
            app.back();
            if (edit == null) app.push(new ProductScreen(p));
            app.toast(edit == null ? "Товар добавлен" : "Изменения сохранены");
        });
    }

    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }
    private static double parseD(String s) { try { return Double.parseDouble(s.replace(',', '.').replaceAll("[\\s\\u00A0\\u202F]+", "")); } catch (Exception e) { return -1; } }
}
