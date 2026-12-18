package ru.tehnosklad.screens;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Sale;
import ru.tehnosklad.ui.Ui;

/** Отчёты: продажи, залежавшийся товар (более 1 и 2 лет) и наличие по функциональному назначению. */
public class ReportsScreen extends Screen {
    public static final int SALES = 0, AGED = 1, CATEGORIES = 2, MOVES = 3, AUDIT = 4;
    private static final int[] PERIODS = {1, 7, 30};
    private int tabIdx;
    private boolean twoYears;
    private int period = 0;                // индекс в PERIODS
    private List<Sale> loaded;             // продажи за 7 или 30 дней, загруженные по запросу
    private int loadedDays;
    private boolean salesLoading;
    private String salesError;
    private List<Model.Operation> ops;     // журнал движения за выбранный период
    private int opsDays;
    private boolean opsLoading;
    private String opsError;
    private List<Model.AuditEntry> log;    // журнал действий сотрудников
    private int logDays;
    private boolean logLoading;
    private String logError;
    // ответы функций БД; перечитываются, когда приложение обновило данные (snap — список партий на момент запроса)
    private List<Model.AgedRow> aged;
    private Object agedSnap;
    private int agedYears;
    private boolean agedLoading;
    private String agedError;
    private List<Model.CategoryRow> categories;
    private Object categoriesSnap;
    private boolean categoriesLoading;
    private String categoriesError;

    public ReportsScreen(int tab, boolean twoYears) { this.tabIdx = tab; this.twoYears = twoYears; }

    @Override public String tab() { return "Отчёты"; }

    @Override
    public View build() {
        LinearLayout b = Ui.col(app);
        b.addView(largeTitle("Отчёты", iconButton("share", "Отправить отчёт", v -> shareCsv())));
        // вкладки — по уровню доступа: продавец видит только свои продажи, кладовщик — склад, руководитель — всё
        List<Integer> tabs = new ArrayList<>();
        if (app.user.canSeeSales()) tabs.add(SALES);
        if (app.user.canSeeStockReports()) { tabs.add(AGED); tabs.add(CATEGORIES); tabs.add(MOVES); }
        if (app.user.canSeeAudit()) tabs.add(AUDIT);
        if (!tabs.contains(tabIdx)) tabIdx = tabs.get(0);
        if (tabs.size() > 1) {
            LinearLayout chips = Ui.row(app);
            View selected = null;
            for (int t : tabs) {
                TextView c = Ui.chip(app, tabTitle(t), t == tabIdx, v -> { tabIdx = t; resetScroll(); app.render(); });
                LinearLayout.LayoutParams p = Ui.wrap(); p.rightMargin = Ui.dp(app, 8);
                chips.addView(c, p);
                if (t == tabIdx) selected = c;
            }
            android.widget.HorizontalScrollView hs = Ui.hscroll(app, chips);
            b.addView(Ui.margins(hs, app, 0, 4, 0, 4));
            if (selected != null) Ui.reveal(hs, selected);
        }
        if (tabIdx == SALES) sales(b);
        else if (tabIdx == AGED) aged(b);
        else if (tabIdx == CATEGORIES) byCategory(b);
        else if (tabIdx == MOVES) moves(b);
        else audit(b);
        return page(b, true);
    }

    private String tabTitle(int t) {
        switch (t) {
            case SALES: return app.user.ownSalesOnly() ? "Мои продажи" : "Продажи";
            case AGED: return "Залежалые";
            case CATEGORIES: return "По назначению";
            case MOVES: return "Движение";
            default: return "Журнал";
        }
    }

    private LinearLayout periods(String[] names) {
        return Ui.margins(Ui.segmented(app, names, period, i -> {
            period = i;
            salesError = null; opsError = null; logError = null;
            resetScroll();
            app.render();
        }), app, 16, 12, 16, 0);
    }

    private View loadError(String msg, Runnable retry) {
        LinearLayout l = Ui.col(app);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.addView(empty("wifi_off", msg));
        l.addView(Ui.margins(Ui.button(app, "Повторить", null, Ui.Kind.TONAL, v -> retry.run()), app, 32, 0, 32, 16));
        return l;
    }

    // ---------------------------------------------------------------- движение товара
    private static final java.util.Map<String, String> OP_NAMES = java.util.Map.of("RECEIPT", "Приёмка", "MOVE", "Перемещение",
            "SALE", "Продажа", "RETURN", "Возврат", "WRITE_OFF", "Списание", "ADJUST", "Инвентаризация");

    private void moves(LinearLayout b) {
        b.addView(periods(new String[]{"Сегодня", "7 дней", "30 дней"}));
        int days = PERIODS[period];
        if (ops == null || opsDays != days) {
            if (opsError != null) {
                b.addView(loadError(opsError, () -> { opsError = null; app.render(); }));
                return;
            }
            if (!opsLoading) {
                opsLoading = true;
                app.task(null, () -> repo().operations(days), r -> { opsLoading = false; opsError = null; ops = r; opsDays = days; app.render(); },
                        err -> { opsLoading = false; opsError = err; app.render(); });
            }
            b.addView(empty("bar_chart", "Загрузка…"));
            return;
        }
        int in = 0, out = 0;
        for (Model.Operation o : ops) {
            if (o.op.equals("RECEIPT") || o.op.equals("RETURN") || (o.op.equals("ADJUST") && o.quantity > 0)) in += Math.abs(o.quantity);
            if (o.op.equals("SALE") || o.op.equals("WRITE_OFF") || (o.op.equals("ADJUST") && o.quantity < 0)) out += Math.abs(o.quantity);
        }
        b.addView(summary("Приход, шт.", String.valueOf(in), "Расход, шт.", String.valueOf(out)));
        if (ops.isEmpty()) { b.addView(empty("inventory_2", "Операций нет")); return; }
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern(days == 1 ? "HH:mm" : "dd.MM.yyyy HH:mm");
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < ops.size(); i++) {
            Model.Operation o = ops.get(i);
            if (i > 0) card.addView(Ui.divider(app, 68));
            String icon; int fg, bg; String qty;
            switch (o.op) {
                case "RECEIPT": icon = "add"; fg = Ui.GREEN; bg = Ui.GREEN_BG; qty = "+" + o.quantity; break;
                case "RETURN": icon = "download"; fg = Ui.GREEN; bg = Ui.GREEN_BG; qty = "+" + o.quantity; break;
                case "SALE": icon = "storefront"; fg = Ui.BLUE; bg = Ui.BLUE_BG; qty = "−" + o.quantity; break;
                case "WRITE_OFF": icon = "delete_outline"; fg = Ui.RED; bg = Ui.RED_BG; qty = "−" + o.quantity; break;
                case "ADJUST": icon = "task_alt"; fg = Ui.AMBER; bg = Ui.AMBER_BG; qty = (o.quantity > 0 ? "+" : "−") + Math.abs(o.quantity); break;
                default: icon = "swap_horiz"; fg = Ui.MUTED; bg = Ui.BG; qty = String.valueOf(o.quantity);
            }
            String where = o.op.equals("MOVE") ? o.from + " → " + o.to : o.to != null ? o.to : o.from;
            String sub = o.at.format(f) + " · " + OP_NAMES.getOrDefault(o.op, o.op) + "\n" + o.user
                    + (where == null ? "" : " · " + where) + (o.op.equals("WRITE_OFF") && o.reason != null ? " · " + o.reason : "");
            TextView q = Ui.text(app, qty + " шт.", 15, fg, true);
            card.addView(Ui.listRow(app, Ui.iconTile(app, icon, fg, bg, 40, 12), o.product + " " + o.article, sub, q, false, null));
        }
        b.addView(card);
    }

    // ---------------------------------------------------------------- журнал действий
    private static final java.util.Map<String, String> ACTIONS = java.util.Map.ofEntries(
            java.util.Map.entry("LOGIN", "Вход"), java.util.Map.entry("LOGOUT", "Выход"),
            java.util.Map.entry("LOGIN_FAILED", "Неверный пароль"),
            java.util.Map.entry("LOGIN_BLOCKED", "Вход заблокирован"), java.util.Map.entry("PASSWORD_CHANGED", "Смена пароля"),
            java.util.Map.entry("PRODUCT_CREATE", "Новый товар"), java.util.Map.entry("PRODUCT_UPDATE", "Изменение товара"),
            java.util.Map.entry("PRODUCT_DELETE", "Удаление товара"), java.util.Map.entry("PHOTO_SET", "Новое фото"),
            java.util.Map.entry("PHOTO_DELETE", "Удаление фото"), java.util.Map.entry("DISCOUNT_SET", "Скидка"),
            java.util.Map.entry("DISCOUNT_REMOVE", "Скидка снята"), java.util.Map.entry("SALE", "Продажа"),
            java.util.Map.entry("SALE_CANCEL", "Отмена продажи"), java.util.Map.entry("STOCK_MOVE", "Перемещение"),
            java.util.Map.entry("STOCK_RECEIPT", "Приёмка"), java.util.Map.entry("STOCK_WRITE_OFF", "Списание"),
            java.util.Map.entry("STOCK_ADJUST", "Инвентаризация"), java.util.Map.entry("USER_CREATE", "Новый сотрудник"),
            java.util.Map.entry("USER_DELETE", "Удаление сотрудника"), java.util.Map.entry("USER_ROLE", "Смена роли"),
            java.util.Map.entry("USER_BLOCK", "Доступ закрыт"), java.util.Map.entry("USER_UNBLOCK", "Доступ открыт"),
            java.util.Map.entry("USER_RESET_PASSWORD", "Сброс пароля"), java.util.Map.entry("USER_LOGOUT_ALL", "Выход на всех устройствах"),
            java.util.Map.entry("CURRENCY_RATE", "Курс валюты"), java.util.Map.entry("PRICE_SET", "Цена"),
            java.util.Map.entry("DISCOUNTS_EXPIRED", "Скидки истекли"));

    private void audit(LinearLayout b) {
        b.addView(periods(new String[]{"Сегодня", "7 дней", "30 дней"}));
        int days = PERIODS[period];
        if (log == null || logDays != days) {
            if (logError != null) {
                b.addView(loadError(logError, () -> { logError = null; app.render(); }));
                return;
            }
            if (!logLoading) {
                logLoading = true;
                app.task(null, () -> repo().audit(days), r -> { logLoading = false; logError = null; log = r; logDays = days; app.render(); },
                        err -> { logLoading = false; logError = err; app.render(); });
            }
            b.addView(empty("bar_chart", "Загрузка…"));
            return;
        }
        if (log.isEmpty()) { b.addView(empty("task_alt", "Записей нет")); return; }
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern(days == 1 ? "HH:mm" : "dd.MM.yyyy HH:mm");
        b.addView(sectionTitle(Ui.plural(log.size(), "запись", "записи", "записей")));
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < log.size(); i++) {
            Model.AuditEntry e = log.get(i);
            if (i > 0) card.addView(Ui.divider(app, 16));
            boolean warn = e.action.equals("LOGIN_FAILED") || e.action.equals("LOGIN_BLOCKED");
            String title = ACTIONS.getOrDefault(e.action, e.action) + (e.details == null || e.details.isEmpty() ? "" : " · " + e.details);
            TextView t = Ui.text(app, e.at.format(f), 13, Ui.SUBTLE, false);
            LinearLayout row = Ui.listRow(app, null, title, e.user, t, false, null);
            if (warn) ((TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(0)).setTextColor(Ui.RED);
            card.addView(row);
        }
        b.addView(card);
    }

    // ---------------------------------------------------------------- продажи
    private List<Sale> salesRows() {
        int days = PERIODS[period];
        if (days == 1) return repo().todaySales();
        if (loaded != null && loadedDays == days) return loaded;
        return null;
    }

    private void sales(LinearLayout b) {
        b.addView(periods(new String[]{"Сегодня", "7 дней", "30 дней"}));
        List<Sale> rows = salesRows();
        if (rows == null) {
            if (salesError != null) {
                b.addView(loadError(salesError, () -> { salesError = null; app.render(); }));
                return;
            }
            int days = PERIODS[period];
            if (!salesLoading) {
                salesLoading = true;
                app.task(null, () -> repo().sales(days), r -> { salesLoading = false; salesError = null; loaded = r; loadedDays = days; app.render(); },
                        err -> { salesLoading = false; salesError = err; app.render(); });
            }
            b.addView(empty("bar_chart", "Загрузка…"));
            return;
        }
        int units = 0; double sum = 0;
        for (Sale x : rows) if (!x.canceled) { units += x.quantity; sum += x.total; }
        b.addView(summary("Продано, шт.", String.valueOf(units), "Сумма", Ui.rub(sum)));
        if (rows.isEmpty()) { b.addView(empty("storefront", "Продаж нет")); return; }
        b.addView(sectionTitle(PERIODS[period] == 1 ? "Сегодня" : "За " + PERIODS[period] + " дней"));
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern(PERIODS[period] == 1 ? "HH:mm" : "dd.MM.yyyy HH:mm");
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < rows.size(); i++) {
            Sale x = rows.get(i);
            if (i > 0) card.addView(Ui.divider(app, 16));
            LinearLayout tr = Ui.col(app);
            tr.setGravity(Gravity.END);
            TextView money = Ui.text(app, Ui.rub(x.total), 15, x.canceled ? Ui.SUBTLE : Ui.TEXT, true);
            if (x.canceled) money.setPaintFlags(money.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            tr.addView(money, Ui.wrap()); // wrap, иначе в вертикальном столбце текст растягивается и встаёт влево
            LinearLayout.LayoutParams lp = Ui.wrap(); lp.topMargin = Ui.dp(app, 3);
            tr.addView(x.canceled ? Ui.pill(app, "отменена", Ui.RED, Ui.RED_BG)
                    : Ui.text(app, x.quantity + " шт.", 12, Ui.SUBTLE, false), lp);
            LinearLayout row = Ui.listRow(app, null, x.product + " " + x.article,
                    x.soldAt.format(f) + " · " + x.seller + "\n" + x.location, tr, false, x.canCancel ? v -> cancelSale(x) : null);
            card.addView(row);
        }
        b.addView(card);
    }

    private void cancelSale(Sale x) {
        Ui.dialog(app, "Отменить продажу?", x.product + " " + x.article + " · " + x.quantity + " шт. · " + Ui.rub(x.total),
                null, "Нет", "Отменить", Ui.Kind.DANGER, () -> {
                    app.task("Отменяем…", () -> { repo().cancelSale(x); return PERIODS[period] == 1 ? null : repo().sales(PERIODS[period]); },
                            r -> { if (r != null) loaded = r; app.render(); app.toast("Продажа отменена"); });
                    return true;
                });
    }

    // ---------------------------------------------------------------- залежавшийся товар
    private void aged(LinearLayout b) {
        b.addView(Ui.margins(Ui.segmented(app, new String[]{"Более 1 года", "Более 2 лет"}, twoYears ? 1 : 0,
                i -> { twoYears = i == 1; agedError = null; resetScroll(); app.render(); }), app, 16, 12, 16, 0));
        int years = twoYears ? 2 : 1;
        Object snap = repo().batches();
        if (aged == null || agedYears != years || agedSnap != snap) {
            if (agedError != null) {
                b.addView(loadError(agedError, () -> { agedError = null; app.render(); }));
                return;
            }
            if (!agedLoading) {
                agedLoading = true;
                app.task(null, () -> repo().agedStock(years),
                        r -> { agedLoading = false; aged = r; agedYears = years; agedSnap = snap; app.render(); },
                        err -> { agedLoading = false; agedError = err; app.render(); });
            }
            b.addView(empty("bar_chart", "Загрузка…"));
            return;
        }
        List<Model.AgedRow> rows = aged;
        double sum = 0; for (Model.AgedRow x : rows) sum += x.total;
        b.addView(summary("Партий", String.valueOf(rows.size()), "На сумму", Ui.rub(sum)));
        if (rows.isEmpty()) { b.addView(empty("task_alt", "Таких партий нет")); return; }
        b.addView(sectionTitle("Склады · от старых к новым"));
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < rows.size(); i++) {
            Model.AgedRow x = rows.get(i);
            if (i > 0) card.addView(Ui.divider(app, 68));
            int ci = java.util.Arrays.asList(Model.CATEGORIES).indexOf(x.category);
            LinearLayout tr = Ui.col(app);
            tr.setGravity(Gravity.END);
            tr.addView(Ui.text(app, x.days + " дн.", 15, twoYears ? Ui.RED : Ui.AMBER, true));
            card.addView(Ui.listRow(app, Ui.iconTile(app, HomeScreen.CAT_ICONS[Math.max(ci, 0)], twoYears ? Ui.RED : Ui.AMBER,
                            twoYears ? Ui.RED_BG : Ui.AMBER_BG, 40, 12),
                    x.product + " " + x.article,
                    x.quantity + " шт. · " + Ui.rub(x.total) + "\n" + x.location + "\nпоступил " + Ui.date(x.arrivalDate), tr, true,
                    v -> {
                        Model.Product p = repo().product(x.article); // товар мог появиться на сервере после загрузки списка
                        if (p != null) app.push(new ProductScreen(p)); else app.toast("Обновите данные и повторите");
                    }));
        }
        b.addView(card);
    }

    private void byCategory(LinearLayout b) {
        Object snap = repo().batches();
        if (categories == null || categoriesSnap != snap) {
            if (categoriesError != null) {
                b.addView(loadError(categoriesError, () -> { categoriesError = null; app.render(); }));
                return;
            }
            if (!categoriesLoading) {
                categoriesLoading = true;
                app.task(null, () -> repo().stockByCategory(),
                        r -> { categoriesLoading = false; categories = r; categoriesSnap = snap; app.render(); },
                        err -> { categoriesLoading = false; categoriesError = err; app.render(); });
            }
            b.addView(empty("bar_chart", "Загрузка…"));
            return;
        }
        double total = 0; int units = 0;
        for (Model.CategoryRow x : categories) { total += x.total; units += x.warehouseQty + x.shopQty; }
        b.addView(summary("Всего, шт.", String.valueOf(units), "Сумма", Ui.rub(total)));
        double max = Math.max(total, 1); // полоска = доля от общей суммы, как и проценты справа
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < categories.size(); i++) {
            Model.CategoryRow x = categories.get(i);
            if (i > 0) card.addView(Ui.divider(app, 16));
            LinearLayout r = Ui.col(app);
            r.setPadding(Ui.dp(app, 16), Ui.dp(app, 14), Ui.dp(app, 16), Ui.dp(app, 16));
            r.setBackground(Ui.pressable(Ui.SURFACE, 0, app));
            final String cat = x.category;
            int ci = Math.max(java.util.Arrays.asList(Model.CATEGORIES).indexOf(cat), 0);
            r.setOnClickListener(v -> app.push(new ProductsScreen(cat, false)));
            LinearLayout h = Ui.row(app);
            h.addView(Ui.iconTile(app, HomeScreen.CAT_ICONS[ci], Ui.BLUE, Ui.BLUE_BG, 36, 12));
            LinearLayout.LayoutParams tl = Ui.weight(1); tl.leftMargin = Ui.dp(app, 12);
            h.addView(Ui.text(app, cat, 16, Ui.TEXT, true), tl);
            h.addView(Ui.text(app, Math.round(x.total / Math.max(total, 1) * 100) + "%", 15, Ui.TEXT, true));
            r.addView(h);
            r.addView(Ui.margins(Ui.text(app, Ui.plural(x.models, "модель", "модели", "моделей") + " · склад " + x.warehouseQty
                    + " · зал " + x.shopQty + " шт.\n" + Ui.rub(x.total), 13, Ui.SUBTLE, false), app, 48, 6, 0, 10));
            LinearLayout bar = Ui.row(app);
            bar.setBackground(Ui.round(Ui.DIVIDER, 3, app));
            View fill = new View(app);
            fill.setBackground(Ui.round(Ui.BLUE, 3, app));
            bar.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(app, 6), (float) (x.total / max)));
            View rest = new View(app);
            bar.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(app, 6), (float) (1 - x.total / max) + 0.0001f));
            LinearLayout.LayoutParams bp = Ui.matchW(); bp.leftMargin = Ui.dp(app, 48);
            r.addView(bar, bp);
            card.addView(r);
        }
        b.addView(Ui.margins(card, app, 16, 16, 16, 0));
    }

    private View summary(String l1, String v1, String l2, String v2) {
        LinearLayout r = Ui.tileRow(app, Ui.statTile(app, l1, v1, Ui.TEXT), Ui.statTile(app, l2, v2, Ui.TEXT));
        r.setPadding(Ui.dp(app, 16), Ui.dp(app, 14), Ui.dp(app, 16), Ui.dp(app, 4));
        return r;
    }

    /** Отчёт сохраняется файлом CSV (UTF-8 с BOM, разделитель «;» — так его открывает Excel) и уходит через меню «Поделиться». */
    private void shareCsv() {
        StringBuilder csv = new StringBuilder();
        String title;
        List<Sale> sold = salesRows();
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        if (tabIdx == SALES) {
            if (sold == null) { app.toast("Отчёт ещё загружается"); return; }
            title = "Продажи за " + (PERIODS[period] == 1 ? "сегодня" : PERIODS[period] + " дней");
            csv.append(Ui.csv("Дата", "Изделие", "Модель", "Место", "Продавец", "Кол-во", "Цена, руб.", "Сумма, руб.", "Отменена"));
            for (Sale x : sold)
                csv.append(Ui.csv(x.soldAt.format(f), x.product, x.article, x.location, x.seller, x.quantity,
                        Ui.money(x.price), Ui.money(x.total), x.canceled ? "да" : ""));
        } else if (tabIdx == AGED) {
            if (aged == null || agedYears != (twoYears ? 2 : 1)) { app.toast("Отчёт ещё загружается"); return; }
            title = "Товар на складе более " + (twoYears ? "2 лет" : "1 года");
            csv.append(Ui.csv("Изделие", "Модель", "Склад", "Дата поступления", "Дней", "Кол-во", "Сумма, руб."));
            for (Model.AgedRow x : aged)
                csv.append(Ui.csv(x.product, x.article, x.location, Ui.date(x.arrivalDate), x.days,
                        x.quantity, Ui.money(x.total)));
        } else if (tabIdx == MOVES) {
            if (ops == null) { app.toast("Отчёт ещё загружается"); return; }
            title = "Движение товара за " + (PERIODS[period] == 1 ? "сегодня" : PERIODS[period] + " дней");
            csv.append(Ui.csv("Дата", "Операция", "Изделие", "Модель", "Откуда", "Куда", "Кол-во", "Причина", "Сотрудник"));
            for (Model.Operation o : ops)
                csv.append(Ui.csv(o.at.format(f), OP_NAMES.getOrDefault(o.op, o.op), o.product, o.article, o.from, o.to,
                        o.quantity, o.reason, o.user));
        } else if (tabIdx == AUDIT) {
            if (log == null) { app.toast("Отчёт ещё загружается"); return; }
            title = "Журнал действий";
            csv.append(Ui.csv("Дата", "Сотрудник", "Действие", "Подробности"));
            for (Model.AuditEntry e : log)
                csv.append(Ui.csv(e.at.format(f), e.user, ACTIONS.getOrDefault(e.action, e.action), e.details));
        } else {
            if (categories == null) { app.toast("Отчёт ещё загружается"); return; }
            title = "Наличие по функциональному назначению";
            csv.append(Ui.csv("Назначение", "Кол-во", "Сумма, руб."));
            for (Model.CategoryRow x : categories)
                csv.append(Ui.csv(x.category, x.warehouseQty + x.shopQty, Ui.money(x.total)));
        }
        File dir = new File(app.getCacheDir(), "reports");
        File[] old = dir.listFiles();
        if (old != null) for (File x : old) x.delete();
        File file = new File(dir, title + " " + Ui.date(LocalDate.now()) + ".csv");
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("reports");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                w.write('\uFEFF'); // по метке BOM Excel узнаёт UTF-8 и показывает русские буквы
                w.write(csv.toString());
            }
        } catch (IOException e) { app.toast("Не удалось сохранить отчёт"); return; }
        Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".files", file);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.setClipData(ClipData.newRawUri(title, uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        app.startActivity(Intent.createChooser(i, "Отправить отчёт"));
    }
}
