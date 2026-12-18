package ru.tehnosklad.screens;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Batch;
import ru.tehnosklad.data.Model.Location;
import ru.tehnosklad.data.Model.Param;
import ru.tehnosklad.data.Model.Product;
import ru.tehnosklad.data.PhotoCache;
import ru.tehnosklad.ui.Ui;

public class ProductScreen extends Screen {
    private final int productId;
    private Product p;

    public ProductScreen(Product p) { this.productId = p.id; this.p = p; }

    @Override public String tab() { return "Товары"; }

    @Override
    public View build() {
        Product fresh = repo().productById(productId);
        if (fresh == null) {
            LinearLayout gone = Ui.col(app);
            gone.addView(navBar(null));
            gone.addView(empty("inventory_2", "Товар удалён"));
            return page(gone, true);
        }
        p = fresh;
        boolean edit = app.user.canEditProducts();
        LinearLayout b = Ui.col(app);
        List<View> acts = new ArrayList<>();
        acts.add(iconButton("share", "Поделиться", v -> share()));
        if (edit) acts.add(iconButton("edit", "Изменить", v -> app.push(new ProductFormScreen(p))));
        if (app.user.canDeleteProducts()) {
            acts.add(iconButton("delete", "Удалить", v -> confirmDelete()));
        }
        b.addView(navBar(null, acts.toArray(new View[0])));
        b.addView(hero(edit));

        LinearLayout info = Ui.col(app);
        info.setPadding(Ui.dp(app, 20), 0, Ui.dp(app, 20), 0);
        info.addView(Ui.text(app, p.category + " · " + p.manufacturer + " (" + p.country + ")", 14, Ui.SUBTLE, false));
        info.addView(Ui.margins(Ui.text(app, p.name + " " + p.model, 22, Ui.TEXT, true), app, 0, 6, 0, 12));
        LinearLayout price = Ui.row(app);
        price.setGravity(Gravity.BOTTOM);
        price.addView(Ui.fit(Ui.text(app, Ui.rub(p.finalPrice()), 32, Ui.TEXT, true), 20));
        if (p.hasDiscount()) {
            TextView old = Ui.text(app, Ui.rub(p.priceRub), 16, Ui.SUBTLE, false);
            old.setPaintFlags(old.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            LinearLayout.LayoutParams op = Ui.wrap(); op.leftMargin = Ui.dp(app, 10); op.bottomMargin = Ui.dp(app, 4);
            price.addView(old, op);
        }
        info.addView(price);
        if (!"RUB".equals(p.currency))
            info.addView(Ui.margins(Ui.text(app, "≈ " + Ui.amount(p.priceCurrency) + " " + p.currency, 14, Ui.MUTED, false), app, 0, 4, 0, 0));
        TextView tag = p.hasDiscount()
                ? Ui.pill(app, "−" + Ui.num(p.discountPct, 1) + "% · " + p.discountReason
                        + (p.discountTo == null ? "" : " · до " + Ui.date(p.discountTo)), Ui.AMBER, Ui.AMBER_BG)
                : Ui.pill(app, "Гарантия " + p.warrantyMonths + " мес.", Ui.BLUE_DARK, Ui.BLUE_BG);
        LinearLayout.LayoutParams tp = Ui.wrap(); tp.topMargin = Ui.dp(app, 12);
        info.addView(tag, tp);
        if (p.hasNextDiscount()) {
            TextView next = Ui.pill(app, "С " + Ui.date(p.nextFrom) + (p.nextTo == null ? "" : " по " + Ui.date(p.nextTo))
                    + " скидка " + Ui.num(p.nextPct, 1) + "% · " + p.nextReason, Ui.BLUE_DARK, Ui.BLUE_BG);
            LinearLayout.LayoutParams np = Ui.wrap(); np.topMargin = Ui.dp(app, 8);
            info.addView(next, np);
        }
        b.addView(info);

        List<Batch> items = repo().batchesOf(p);
        // действия зависят от уровня доступа: первое — главная кнопка, остальные — по две в ряд
        List<Action> acts2 = new ArrayList<>();
        if (app.user.canSell()) acts2.add(new Action(items.isEmpty() ? "Нет в наличии" : "Продать", null, items.isEmpty(), v -> sell()));
        if (app.user.canStock()) acts2.add(new Action("Приёмка", "add", false, v -> receive()));
        if (app.user.canDiscount()) acts2.add(new Action("Скидка", "sell", false, v -> discount()));
        if (app.user.canMove()) acts2.add(new Action("Переместить", "swap_horiz", items.isEmpty(), v -> move()));
        for (int i = 0; i < acts2.size(); i++) {
            if (i == 0) { b.addView(Ui.margins(acts2.get(0).button(Ui.Kind.PRIMARY), app, 16, 18, 16, 0)); continue; }
            LinearLayout row = Ui.row(app);
            row.setPadding(Ui.dp(app, 16), Ui.dp(app, 10), Ui.dp(app, 16), 0);
            row.addView(acts2.get(i).button(Ui.Kind.TONAL), Ui.weight(1));
            if (i + 1 < acts2.size()) {
                row.addView(Ui.space(app, 0), new LinearLayout.LayoutParams(Ui.dp(app, 10), 1));
                row.addView(acts2.get(++i).button(Ui.Kind.TONAL), Ui.weight(1));
            }
            b.addView(row);
        }

        b.addView(sectionTitle("Характеристики"));
        LinearLayout ch = Ui.card(app);
        kv(ch, "Дата изготовления", Ui.date(p.manufactureDate), true);
        kv(ch, "Гарантия до", Ui.date(p.warrantyUntil()), false);
        for (Param x : p.params) kv(ch, x.name, x.value, false);
        b.addView(ch);

        int total = 0; for (Batch x : items) total += x.quantity;
        b.addView(sectionTitle("Наличие · " + total + " шт."));
        if (items.isEmpty()) b.addView(empty("inventory_2", "Товара нет в наличии"));
        else {
            LinearLayout av = Ui.card(app);
            for (int i = 0; i < items.size(); i++) {
                Batch x = items.get(i);
                if (i > 0) av.addView(Ui.divider(app, 68));
                LinearLayout tr = Ui.col(app);
                tr.setGravity(Gravity.END);
                tr.addView(Ui.text(app, x.quantity + " шт.", 15, Ui.TEXT, true), Ui.wrap()); // wrap — чтобы прижималось вправо
                LinearLayout.LayoutParams lp = Ui.wrap(); lp.topMargin = Ui.dp(app, 4);
                if (x.ageLevel() == 2) tr.addView(Ui.pill(app, "> 2 лет", Ui.RED, Ui.RED_BG), lp);
                else if (x.ageLevel() == 1) tr.addView(Ui.pill(app, "> 1 года", Ui.AMBER, Ui.AMBER_BG), lp);
                boolean stock = app.user.canStock();
                av.addView(Ui.listRow(app, Ui.iconTile(app, x.location.isWarehouse() ? "warehouse" : "storefront", Ui.MUTED, Ui.BG, 40, 12),
                        x.location.name, "поступил " + Ui.date(x.arrivalDate), tr, stock, stock ? v -> stockMenu(x) : null));
            }
            b.addView(av);
        }
        return page(b, true);
    }

    // ---------------------------------------------------------------- фото
    private View hero(boolean edit) {
        int w = app.getResources().getDisplayMetrics().widthPixels;
        FrameLayout f = photo(p, w, 24, 72);
        f.setElevation(Ui.dp(app, 1));
        if (edit) {
            TextView pill = Ui.semi(app, "", 13, Ui.BLUE_DARK);
            pill.setText(Ui.withIcon(app, p.photo == null ? "add" : "edit", p.photo == null ? "Добавить фото" : "Изменить фото"));
            pill.setPadding(Ui.dp(app, 12), Ui.dp(app, 7), Ui.dp(app, 14), Ui.dp(app, 7));
            pill.setBackground(Ui.round(0xF2FFFFFF, 999, app));
            pill.setElevation(Ui.dp(app, 2));
            pill.setOnClickListener(v -> photoMenu());
            FrameLayout.LayoutParams pl = Ui.frame(-2, -2, Gravity.BOTTOM | Gravity.END);
            pl.setMargins(0, 0, Ui.dp(app, 12), Ui.dp(app, 12));
            f.addView(pill, pl);
        }
        f.setOnClickListener(v -> { if (p.photo != null) fullScreen(); else if (edit) photoMenu(); });
        LinearLayout.LayoutParams hp = Ui.lp(-1, Ui.dp(app, 240));
        hp.setMargins(Ui.dp(app, 16), Ui.dp(app, 4), Ui.dp(app, 16), Ui.dp(app, 16));
        f.setLayoutParams(hp);
        return f;
    }

    private void photoMenu() {
        LinearLayout c = Ui.col(app);
        c.addView(Ui.margins(Ui.text(app, "Фото товара", 22, Ui.TEXT, true), app, 24, 0, 24, 4));
        c.addView(Ui.space(app, 8));
        final BottomSheetDialog[] ref = new BottomSheetDialog[1];
        LinearLayout list = Ui.col(app);
        list.setBackground(Ui.round(Ui.BG, 18, app));
        list.setClipToOutline(true);
        list.addView(menuRow("add", "Сфотографировать", () -> { ref[0].dismiss(); app.takePhoto(this::upload); }));
        list.addView(Ui.divider(app, 56));
        list.addView(menuRow("inventory_2", "Выбрать из галереи", () -> { ref[0].dismiss(); app.pickPhoto(this::upload); }));
        if (p.photo != null) {
            list.addView(Ui.divider(app, 56));
            LinearLayout del = menuRow("delete_outline", "Удалить фото", () -> { ref[0].dismiss(); deletePhoto(); });
            list.addView(del);
        }
        c.addView(Ui.margins(list, app, 20, 0, 20, 8));
        ref[0] = Ui.sheet(app, c);
    }

    private LinearLayout menuRow(String icon, String title, Runnable on) {
        LinearLayout r = Ui.listRow(app, Ui.iconTile(app, icon, Ui.BLUE, Ui.SURFACE, 32, 10), title, null, null, true, v -> on.run());
        r.setBackground(Ui.pressable(Ui.BG, 0, app));
        return r;
    }

    private void upload(Uri uri) {
        Product target = p;
        app.task("Загружаем фото…", () -> {
            try {
                byte[] jpeg = PhotoCache.prepareUpload(app, uri);
                repo().setPhoto(target, jpeg);
                return null;
            } finally {
                app.clearCameraTemp();
            }
        }, r -> { app.render(); app.toast("Фото сохранено"); });
    }

    private void deletePhoto() {
        Ui.dialog(app, "Удалить фото?", "Фото пропадёт у всех сотрудников.", null, "Отмена", "Удалить", Ui.Kind.DANGER, () -> {
            app.task("Удаляем фото…", () -> { repo().deletePhoto(p); return null; }, r -> { app.render(); app.toast("Фото удалено"); });
            return true;
        });
    }

    /** Фото на весь экран; закрывается нажатием или жестом «назад». */
    private void fullScreen() {
        Dialog d = new Dialog(app, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout f = new FrameLayout(app);
        f.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(app);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription("Фото: " + p.name + " " + p.model);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        TextView close = Ui.icon(app, "close", 26, Color.WHITE);
        close.setContentDescription("Закрыть");
        close.setBackground(Ui.round(0x55000000, 999, app));
        FrameLayout.LayoutParams cl = Ui.frame(Ui.dp(app, 48), Ui.dp(app, 48), Gravity.TOP | Gravity.END);
        cl.setMargins(0, Ui.dp(app, 40), Ui.dp(app, 16), 0);
        f.addView(close, cl);
        close.setOnClickListener(v -> d.dismiss());
        f.setOnClickListener(v -> d.dismiss());
        d.setContentView(f);
        Window w = d.getWindow();
        if (w != null) w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        app.photos.show(p, iv, Math.max(app.getResources().getDisplayMetrics().widthPixels, app.getResources().getDisplayMetrics().heightPixels), null);
        d.show();
    }

    // ---------------------------------------------------------------- остальное
    private void kv(LinearLayout card, String k, String v, boolean first) {
        if (!first) card.addView(Ui.divider(app, 16));
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 16), Ui.dp(app, 13), Ui.dp(app, 16), Ui.dp(app, 13));
        r.addView(Ui.text(app, k, 15, Ui.MUTED, false), Ui.weight(1));
        TextView val = Ui.text(app, v, 15, Ui.TEXT, false);
        val.setGravity(Gravity.END);
        r.addView(val);
        card.addView(r);
    }

    private void share() {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, p.name + " " + p.model + " (" + p.manufacturer + ") — " + Ui.rub(p.finalPrice()));
        app.startActivity(Intent.createChooser(i, "Поделиться товаром"));
    }

    private void confirmDelete() {
        int units = 0; for (Batch x : repo().batchesOf(p)) units += x.quantity;
        Ui.dialog(app, "Удалить товар?", p.name + " " + p.model + (units > 0 ? " и все его партии (" + units + " шт.) будут удалены. " : " будет удалён. ")
                        + "Отменить это нельзя.", null,
                "Отмена", "Удалить", Ui.Kind.DANGER, () -> {
                    app.task("Удаляем товар…", () -> { repo().deleteProduct(p); return null; }, r -> { app.back(); app.toast("Товар удалён"); });
                    return true;
                });
    }

    private void discount() {
        // в диалоге — действующая скидка, а если её нет — запланированная: их и меняет администратор
        boolean active = p.hasDiscount(), planned = !active && p.hasNextDiscount();
        double pct0 = active ? p.discountPct : planned ? p.nextPct : 0;
        String reason0 = active ? p.discountReason : planned ? p.nextReason : null;
        LocalDate[] from = {planned ? p.nextFrom : LocalDate.now()};
        LocalDate[] to = {active ? p.discountTo : planned ? p.nextTo : null};

        LinearLayout box = Ui.col(app);
        Ui.Field pct = new Ui.Field(app, "Скидка, %", pct0 > 0 ? Ui.num(pct0, 1) : "", "От 1 до 99", null, Ui.Field.number());
        int ri = reason0 == null ? 0 : Math.max(0, Arrays.asList(Model.DISCOUNT_REASONS).indexOf(reason0));
        Ui.Picker reason = new Ui.Picker(app, "Причина", Model.DISCOUNT_REASONS, ri, null);
        Ui.Field fFrom = new Ui.Field(app, "С", Ui.date(from[0]), null, null, android.text.InputType.TYPE_CLASS_DATETIME);
        Ui.Field fTo = new Ui.Field(app, "По", to[0] == null ? "" : Ui.date(to[0]), "Без срока", null, android.text.InputType.TYPE_CLASS_DATETIME);
        dateField(fFrom, () -> from[0], LocalDate::now, false, d -> {
            from[0] = d;
            if (to[0] != null && to[0].isBefore(d)) { to[0] = d; fTo.edit.setText(Ui.date(d)); }
        });
        dateField(fTo, () -> to[0] == null ? from[0] : to[0], () -> from[0], true, d -> to[0] = d);
        LinearLayout dates = Ui.row(app);
        dates.setGravity(Gravity.TOP);
        dates.addView(fFrom.view, Ui.weight(1));
        dates.addView(Ui.space(app, 0), new LinearLayout.LayoutParams(Ui.dp(app, 10), 1));
        dates.addView(fTo.view, Ui.weight(1));
        box.addView(pct.view, Ui.matchW());
        box.addView(Ui.margins(reason.view, app, 0, 14, 0, 0));
        box.addView(Ui.margins(dates, app, 0, 14, 0, 0));
        final Dialog[] d = new Dialog[1];
        if (active || planned) {
            TextView off = Ui.button(app, "Снять скидку", null, Ui.Kind.TEXT, v -> {
                d[0].dismiss();
                app.task("Снимаем скидку…", () -> { repo().setDiscount(p, 0, null, null, null); return null; },
                        r -> { app.render(); app.toast("Скидка снята"); });
            });
            off.setTextColor(Ui.RED);
            box.addView(Ui.margins(off, app, 0, 8, 0, 0));
        }
        d[0] = Ui.dialog(app, "Скидка на товар", p.name + " · " + Ui.rub(p.priceRub), box, "Отмена", "Применить", Ui.Kind.PRIMARY, () -> {
            pct.error(null); fTo.error(null);
            double v;
            try { v = Double.parseDouble(pct.value().replace(',', '.')); } catch (NumberFormatException e) { v = -1; }
            if (v < 1 || v > 99) { pct.error("Введите число от 1 до 99"); return false; }
            if (to[0] != null && to[0].isBefore(from[0])) { fTo.error("Раньше даты «С»"); return false; }
            double fv = v;
            LocalDate f = from[0], t = to[0];
            app.task("Назначаем скидку…", () -> { repo().setDiscount(p, fv, reason.value(), f, t); return null; }, r -> {
                d[0].dismiss();
                app.render();
                app.toast(f.isAfter(LocalDate.now()) ? "Скидка " + Ui.num(fv, 1) + "% начнётся " + Ui.date(f)
                        : "Скидка " + Ui.num(fv, 1) + "% назначена" + (t == null ? "" : " до " + Ui.date(t)));
            }, pct::error);
            return false;
        });
    }

    /**
     * Поле даты открывает календарь вместо клавиатуры. min — самая ранняя дата, которую можно выбрать,
     * clearable — в календаре есть кнопка «Без срока», которая очищает поле.
     */
    private void dateField(Ui.Field f, java.util.function.Supplier<LocalDate> current, java.util.function.Supplier<LocalDate> min, boolean clearable,
                           java.util.function.Consumer<LocalDate> onPick) {
        f.edit.setFocusable(false);
        f.edit.setOnClickListener(v -> {
            LocalDate c = current.get();
            android.app.DatePickerDialog dp = new android.app.DatePickerDialog(app, (w, y, m, day) -> {
                LocalDate picked = LocalDate.of(y, m + 1, day);
                f.edit.setText(Ui.date(picked));
                f.error(null);
                onPick.accept(picked);
            }, c.getYear(), c.getMonthValue() - 1, c.getDayOfMonth());
            dp.getDatePicker().setMinDate(min.get().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
            if (clearable) dp.setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "Без срока", (dlg, which) -> {
                f.edit.setText("");
                onPick.accept(null);
            });
            dp.show();
        });
    }

    private void move() {
        List<Batch> items = repo().batchesOf(p);
        String[] from = new String[items.size()];
        for (int i = 0; i < items.size(); i++) from[i] = items.get(i).location.name + "\n" + items.get(i).quantity + " шт. · с\u00A0" + Ui.date(items.get(i).arrivalDate);
        List<Location> locs = repo().locations();
        String[] to = new String[locs.size()];
        for (int i = 0; i < locs.size(); i++) to[i] = locs.get(i).name;

        LinearLayout box = Ui.col(app);
        Ui.Field n = new Ui.Field(app, "Количество, шт.", "1", null, "Доступно: " + items.get(0).quantity + " шт.", android.text.InputType.TYPE_CLASS_NUMBER);
        Ui.Picker[] pfr = new Ui.Picker[1];
        Ui.Picker pf = new Ui.Picker(app, "Откуда", from, 0, () -> n.help("Доступно: " + items.get(pfr[0].index).quantity + " шт."));
        pfr[0] = pf;
        Ui.Picker pt = new Ui.Picker(app, "Куда", to, defaultTarget(items.get(0), locs), null);
        box.addView(pf.view, Ui.matchW());
        box.addView(Ui.margins(pt.view, app, 0, 14, 0, 0));
        box.addView(Ui.margins(n.view, app, 0, 14, 0, 0));
        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(app, "Переместить товар", p.name + " " + p.model, box, "Отмена", "Переместить", Ui.Kind.PRIMARY, () -> {
            n.error(null);
            int q;
            try { q = Integer.parseInt(n.value()); } catch (NumberFormatException e) { q = 0; }
            Batch src = items.get(pf.index);
            Location dst = locs.get(pt.index);
            if (dst.id == src.location.id) { n.error("Выберите другое место — товар уже там"); return false; }
            if (q < 1 || q > src.quantity) { n.error("Введите число от 1 до " + src.quantity); return false; }
            int fq = q;
            app.task("Перемещаем…", () -> repo().move(src, dst, fq), err -> {
                if (err != null) { n.error(err); return; }
                d[0].dismiss();
                app.render();
                app.toast("Перемещено " + fq + " шт. → " + dst.name);
            }, n::error);
            return false;
        });
    }

    private void sell() {
        List<Batch> items = new ArrayList<>(repo().batchesOf(p));
        items.sort((x, y) -> Boolean.compare(x.location.isWarehouse(), y.location.isWarehouse())); // сначала торговый зал
        String[] from = new String[items.size()];
        for (int i = 0; i < items.size(); i++) from[i] = items.get(i).quantity + " шт. · " + items.get(i).location.name;
        int[] qty = {1};
        LinearLayout box = Ui.col(app);
        Ui.Picker[] pf = new Ui.Picker[1];
        TextView count = Ui.text(app, "1", 22, Ui.TEXT, true);
        count.setGravity(android.view.Gravity.CENTER);
        TextView total = Ui.text(app, "", 15, Ui.MUTED, false);
        total.setGravity(android.view.Gravity.CENTER);
        Runnable update = () -> {
            int max = Math.min(999, items.get(pf[0].index).quantity);
            qty[0] = Math.max(1, Math.min(qty[0], max));
            count.setText(String.valueOf(qty[0]));
            total.setText("Итого " + Ui.rub(p.finalPrice() * qty[0]));
        };
        pf[0] = new Ui.Picker(app, "Откуда", from, 0, update);
        if (items.size() > 1) box.addView(pf[0].view, Ui.matchW());

        LinearLayout step = Ui.row(app);
        step.setGravity(android.view.Gravity.CENTER);
        TextView minus = Ui.button(app, "−", null, Ui.Kind.TONAL, v -> { qty[0]--; update.run(); });
        TextView plus = Ui.button(app, "+", null, Ui.Kind.TONAL, v -> { qty[0]++; update.run(); });
        minus.setContentDescription("Меньше");
        plus.setContentDescription("Больше");
        step.addView(minus, new LinearLayout.LayoutParams(Ui.dp(app, 56), Ui.dp(app, 48)));
        step.addView(count, new LinearLayout.LayoutParams(Ui.dp(app, 72), -2));
        step.addView(plus, new LinearLayout.LayoutParams(Ui.dp(app, 56), Ui.dp(app, 48)));
        box.addView(Ui.margins(step, app, 0, items.size() > 1 ? 18 : 4, 0, 0));
        box.addView(Ui.margins(total, app, 0, 10, 0, 0));
        update.run();

        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(app, "Продажа", p.name + " " + p.model, box, "Отмена", "Продать", Ui.Kind.PRIMARY, () -> {
            Batch src = items.get(pf[0].index);
            int q = qty[0];
            double sum = p.finalPrice() * q;
            app.task("Продаём…", () -> { repo().sell(src, q); return null; }, r -> {
                d[0].dismiss();
                app.render();
                app.toast("Продано " + q + " шт. · " + Ui.rub(sum));
            }, err -> {
                d[0].dismiss();
                app.toast(err);
                app.task(null, () -> { repo().refresh(); return null; }, x -> app.render(), e -> { });
            });
            return false;
        });
    }

    /** Кнопка действия с товаром; неактивная — если, например, товара нет в наличии. */
    private final class Action {
        final String label, icon;
        final boolean disabled;
        final View.OnClickListener on;
        Action(String label, String icon, boolean disabled, View.OnClickListener on) { this.label = label; this.icon = icon; this.disabled = disabled; this.on = on; }
        TextView button(Ui.Kind kind) {
            TextView t = Ui.fit(Ui.button(app, label, icon, kind, on), 12); // значок и слово не разъезжаются на две строки
            if (disabled) { t.setEnabled(false); t.setAlpha(.4f); }
            return t;
        }
    }

    // ---------------------------------------------------------------- склад: приёмка, списание, инвентаризация
    private void receive() {
        List<Location> whs = new ArrayList<>();
        for (Location l : repo().locations()) if (l.isWarehouse()) whs.add(l);
        String[] names = new String[whs.size()];
        for (int i = 0; i < names.length; i++) names[i] = whs.get(i).name;
        LinearLayout box = Ui.col(app);
        Ui.Picker to = new Ui.Picker(app, "Склад", names, 0, null);
        Ui.Field n = new Ui.Field(app, "Количество, шт.", "1", null, null, android.text.InputType.TYPE_CLASS_NUMBER);
        if (names.length > 1) box.addView(to.view, Ui.matchW());
        box.addView(Ui.margins(n.view, app, 0, names.length > 1 ? 14 : 0, 0, 0));
        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(app, "Приёмка", p.name + " " + p.model, box, "Отмена", "Принять", Ui.Kind.PRIMARY, () -> {
            n.error(null);
            int q;
            try { q = Integer.parseInt(n.value()); } catch (NumberFormatException e) { q = 0; }
            if (q < 1 || q > 9999) { n.error("От 1 до 9999"); return false; }
            int fq = q;
            Location dst = whs.get(to.index);
            app.task("Принимаем…", () -> { repo().receive(p, dst, fq); return null; }, r -> {
                d[0].dismiss();
                app.render();
                app.toast("Принято " + fq + " шт. → " + dst.name);
            }, n::error);
            return false;
        });
    }

    private void stockMenu(Batch x) {
        LinearLayout c = Ui.col(app);
        c.addView(Ui.margins(Ui.text(app, x.location.name, 22, Ui.TEXT, true), app, 24, 0, 24, 2));
        c.addView(Ui.margins(Ui.text(app, x.quantity + " шт. · поступил " + Ui.date(x.arrivalDate), 14, Ui.SUBTLE, false), app, 24, 0, 24, 12));
        final com.google.android.material.bottomsheet.BottomSheetDialog[] ref = new com.google.android.material.bottomsheet.BottomSheetDialog[1];
        LinearLayout list = Ui.col(app);
        list.setBackground(Ui.round(Ui.BG, 18, app));
        list.setClipToOutline(true);
        list.addView(menuRow("delete_outline", "Списать", () -> { ref[0].dismiss(); writeOff(x); }));
        list.addView(Ui.divider(app, 56));
        list.addView(menuRow("task_alt", "Инвентаризация", () -> { ref[0].dismiss(); adjust(x); }));
        c.addView(Ui.margins(list, app, 20, 0, 20, 8));
        ref[0] = Ui.sheet(app, c);
    }

    private void writeOff(Batch x) {
        LinearLayout box = Ui.col(app);
        Ui.Field n = new Ui.Field(app, "Количество, шт.", "1", null, "Из " + x.quantity + " шт.", android.text.InputType.TYPE_CLASS_NUMBER);
        Ui.Picker reason = new Ui.Picker(app, "Причина", Model.WRITE_OFF_REASONS, 0, null);
        box.addView(n.view, Ui.matchW());
        box.addView(Ui.margins(reason.view, app, 0, 14, 0, 0));
        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(app, "Списание", p.name + " " + p.model + " · " + x.location.name, box, "Отмена", "Списать", Ui.Kind.DANGER, () -> {
            n.error(null);
            int q;
            try { q = Integer.parseInt(n.value()); } catch (NumberFormatException e) { q = 0; }
            if (q < 1 || q > x.quantity) { n.error("От 1 до " + x.quantity); return false; }
            int fq = q;
            String why = reason.value();
            app.task("Списываем…", () -> { repo().writeOff(x, fq, why); return null; }, r -> {
                d[0].dismiss();
                app.render();
                app.toast("Списано " + fq + " шт. · " + why);
            }, n::error);
            return false;
        });
    }

    private void adjust(Batch x) {
        LinearLayout box = Ui.col(app);
        Ui.Field n = new Ui.Field(app, "Фактически, шт.", String.valueOf(x.quantity), null, "По учёту " + x.quantity + " шт.", android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(n.view, Ui.matchW());
        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(app, "Инвентаризация", p.name + " " + p.model + " · " + x.location.name, box, "Отмена", "Сохранить", Ui.Kind.PRIMARY, () -> {
            n.error(null);
            int q;
            try { q = Integer.parseInt(n.value()); } catch (NumberFormatException e) { q = -1; }
            if (q < 0 || q > 99999) { n.error("Введите количество"); return false; }
            if (q == x.quantity) { d[0].dismiss(); app.toast("Остаток совпадает с учётом"); return false; }
            int fq = q, diff = q - x.quantity;
            app.task("Сохраняем…", () -> { repo().adjust(x, fq); return null; }, r -> {
                d[0].dismiss();
                app.render();
                app.toast(diff < 0 ? "Недостача " + (-diff) + " шт." : "Излишек " + diff + " шт.");
            }, n::error);
            return false;
        });
    }

    /** По умолчанию товар со склада везут в зал, а из зала — на склад. */
    private static int defaultTarget(Batch src, List<Location> locs) {
        for (int i = 0; i < locs.size(); i++)
            if (locs.get(i).isWarehouse() != src.location.isWarehouse()) return i;
        return 0;
    }
}
