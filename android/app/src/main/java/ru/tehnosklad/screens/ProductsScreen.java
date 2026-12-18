package ru.tehnosklad.screens;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Product;
import ru.tehnosklad.ui.Ui;

/** Товары, сгруппированные по функциональному назначению. */
public class ProductsScreen extends Screen {
    private String cat;          // null — все назначения
    private boolean searching;
    private String query = "";
    private String loc = null;   // null, «склад» или «магазин»
    private int sort = 0;        // 0 — по названию, 1 — дешёвые, 2 — дорогие
    private boolean onlyDiscount;
    private LinearLayout listBox;

    public ProductsScreen(String cat, boolean search) { this.cat = cat; this.searching = search; }

    @Override public String tab() { return "Товары"; }

    @Override
    public View build() {
        LinearLayout b = Ui.col(app);
        if (searching) b.addView(searchBar());
        else {
            TextView filter = iconButton("filter_list", "Фильтры", v -> filters());
            if (loc != null || sort != 0 || onlyDiscount) filter.setTextColor(Ui.BLUE_DARK);
            TextView search = iconButton("search", "Поиск", v -> { searching = true; app.render(); });
            if (app.user.canEditProducts())
                b.addView(largeTitle("Товары", iconButton("add", "Новый товар", v -> app.push(new ProductFormScreen(null))), search, filter));
            else b.addView(largeTitle("Товары", search, filter));
        }

        LinearLayout chips = Ui.row(app);
        addChip(chips, "Все", null);
        for (String c : Model.CATEGORIES) addChip(chips, c, c);
        android.widget.HorizontalScrollView hs = Ui.hscroll(app, chips);
        b.addView(Ui.margins(hs, app, 0, 4, 0, 4));
        int sel = cat == null ? 0 : 1 + java.util.Arrays.asList(Model.CATEGORIES).indexOf(cat);
        if (sel >= 0 && sel < chips.getChildCount()) Ui.reveal(hs, chips.getChildAt(sel));

        listBox = Ui.col(app);
        fillList();
        b.addView(listBox);
        return page(b, true);
    }

    private void addChip(LinearLayout row, String label, String value) {
        boolean on = value == null ? cat == null : value.equals(cat);
        TextView c = Ui.chip(app, label, on, v -> { cat = value; resetScroll(); app.render(); });
        LinearLayout.LayoutParams p = Ui.wrap();
        p.rightMargin = Ui.dp(app, 8);
        row.addView(c, p);
    }

    private View searchBar() {
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 4), Ui.dp(app, 4), Ui.dp(app, 12), Ui.dp(app, 4));
        r.addView(iconButton("arrow_back", "Закрыть поиск", v -> { searching = false; query = ""; hideKeyboard(); app.render(); }));
        EditText e = new EditText(app);
        e.setHint("Название, модель или фирма");
        e.setText(query);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setTextSize(16);
        e.setPadding(Ui.dp(app, 16), 0, Ui.dp(app, 16), 0);
        e.setMinHeight(Ui.dp(app, 44));
        e.setBackground(Ui.round(Ui.TINT, 999, app));
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString(); fillList(); }
        });
        r.addView(e, Ui.weight(1));
        e.post(() -> {
            e.requestFocus();
            e.setSelection(e.length());
            ((InputMethodManager) app.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(e, 0);
        });
        return r;
    }

    private void hideKeyboard() {
        View f = app.getCurrentFocus();
        if (f != null) ((InputMethodManager) app.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    private void fillList() {
        listBox.removeAllViews();
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Product> rows = new ArrayList<>();
        for (Product p : repo().products()) {
            if (cat != null && !p.category.equals(cat)) continue;
            if (onlyDiscount && !p.hasDiscount()) continue;
            if (loc != null && repo().quantity(p, loc) == 0) continue;
            if (!q.isEmpty() && !(p.name + " " + p.model + " " + p.manufacturer).toLowerCase(Locale.ROOT).contains(q)) continue;
            rows.add(p);
        }
        if (sort == 1) rows.sort(Comparator.comparingDouble(Product::finalPrice));
        else if (sort == 2) rows.sort(Comparator.comparingDouble(Product::finalPrice).reversed());
        else { java.text.Collator col = java.text.Collator.getInstance(new Locale("ru")); rows.sort((x, y) -> col.compare(x.name, y.name)); }
        if (rows.isEmpty()) { listBox.addView(empty("search_off", "Ничего не найдено.\nИзмените поиск или фильтры.")); return; }

        for (int i = 0; i < Model.CATEGORIES.length; i++) {
            String c = Model.CATEGORIES[i];
            List<Product> g = new ArrayList<>();
            for (Product p : rows) if (p.category.equals(c)) g.add(p);
            if (g.isEmpty()) continue;
            int units = 0;
            for (Product p : g) units += repo().quantity(p, null);

            LinearLayout h = Ui.row(app);
            h.setPadding(Ui.dp(app, 20), Ui.dp(app, 18), Ui.dp(app, 20), Ui.dp(app, 8));
            h.addView(Ui.iconTile(app, HomeScreen.CAT_ICONS[i], 0xFFFFFFFF, Ui.BLUE, 30, 10));
            // число моделей — под названием: при крупном шрифте «Холодильники» не рвётся посередине
            LinearLayout ht = Ui.col(app);
            ht.addView(Ui.text(app, c, 18, Ui.TEXT, true));
            ht.addView(Ui.margins(Ui.semi(app, Ui.plural(g.size(), "модель", "модели", "моделей") + " · " + units + " шт.", 12, Ui.SUBTLE), app, 0, 2, 0, 0));
            LinearLayout.LayoutParams tl = Ui.weight(1);
            tl.leftMargin = Ui.dp(app, 10);
            h.addView(ht, tl);
            listBox.addView(h);

            LinearLayout card = Ui.card(app);
            for (int k = 0; k < g.size(); k++) {
                if (k > 0) card.addView(Ui.divider(app, 88));
                card.addView(productRow(g.get(k)));
            }
            listBox.addView(card);
        }
    }

    private View productRow(Product p) {
        int sk = repo().quantity(p, loc == null || Model.WAREHOUSE.equals(loc) ? Model.WAREHOUSE : "-");
        int zal = repo().quantity(p, loc == null || Model.SHOP.equals(loc) ? Model.SHOP : "-");
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 12), Ui.dp(app, 12), Ui.dp(app, 8), Ui.dp(app, 12));
        r.setBackground(Ui.pressable(Ui.SURFACE, 0, app));

        int thumb = Ui.dp(app, 64);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(thumb, thumb);
        tl.rightMargin = Ui.dp(app, 12);
        r.addView(photo(p, thumb, 14, 28), tl);

        // название, цена и наличие — одной колонкой на всю ширину: при крупном шрифте ничего не сжимается
        LinearLayout mid = Ui.col(app);
        TextView title = Ui.semi(app, p.name, 16, Ui.TEXT);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(title);
        mid.addView(Ui.margins(Ui.oneLine(Ui.text(app, p.manufacturer + " · " + p.model, 13, Ui.SUBTLE, false)), app, 0, 2, 0, 6));

        // цена и капсулы переносятся целиком, а не обрезаются троеточием при крупном шрифте
        ViewGroup price = Ui.flow(app);
        TextView now = Ui.text(app, Ui.rub(p.finalPrice()), 17, Ui.TEXT, true);
        price.addView(now);
        if (p.hasDiscount()) {
            TextView old = Ui.oneLine(Ui.text(app, Ui.rub(p.priceRub), 13, 0xFF9AA3AF, false));
            old.setPaintFlags(old.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            // ряд выравнивает по верху — сдвигаем старую цену на одну базовую линию с новой
            old.setPadding(Ui.dp(app, 2), Math.round(old.getPaint().getFontMetrics().ascent - now.getPaint().getFontMetrics().ascent), 0, 0);
            price.addView(old);
        }
        mid.addView(price);

        ViewGroup st = Ui.flow(app);
        if (sk + zal == 0) st.addView(Ui.oneLine(Ui.pill(app, "Нет в наличии", Ui.RED, Ui.RED_BG)));
        else {
            st.addView(Ui.oneLine(Ui.pill(app, "Склад " + sk, sk > 0 ? Ui.BLUE_DARK : 0xFF9AA3AF, sk > 0 ? Ui.BLUE_BG : 0xFFF1F3F6)));
            st.addView(Ui.oneLine(Ui.pill(app, "Зал " + zal, zal > 0 ? Ui.BLUE_DARK : 0xFF9AA3AF, zal > 0 ? Ui.BLUE_BG : 0xFFF1F3F6)));
        }
        if (p.hasDiscount()) st.addView(Ui.oneLine(Ui.pill(app, "−" + Ui.num(p.discountPct, 1) + "%", Ui.AMBER, Ui.AMBER_BG)));
        mid.addView(Ui.margins(st, app, 0, 8, 0, 0));
        r.addView(mid, Ui.weight(1));
        r.addView(Ui.icon(app, "chevron_right", 22, 0xFFC2C8D0));
        r.setOnClickListener(v -> app.push(new ProductScreen(p)));
        return r;
    }

    private void filters() {
        LinearLayout c = Ui.col(app);
        c.addView(Ui.margins(Ui.text(app, "Фильтры", 22, Ui.TEXT, true), app, 24, 0, 24, 8));
        final BottomSheetDialog[] ref = new BottomSheetDialog[1];
        c.addView(sectionTitle("Место хранения"));
        String[] locs = {"Все", "Склады", "Зал"};  // короткие подписи: длинные обрезались в трёх равных частях
        int li = loc == null ? 0 : Model.WAREHOUSE.equals(loc) ? 1 : 2;
        c.addView(Ui.segmented(app, locs, li, i -> { loc = i == 0 ? null : i == 1 ? Model.WAREHOUSE : Model.SHOP; ref[0].dismiss(); app.render(); filters(); }));
        c.addView(sectionTitle("Сортировка"));
        c.addView(Ui.segmented(app, new String[]{"По названию", "Дешевле", "Дороже"}, sort, i -> { sort = i; ref[0].dismiss(); app.render(); filters(); }));
        LinearLayout sw = Ui.row(app);
        sw.setPadding(Ui.dp(app, 20), Ui.dp(app, 18), Ui.dp(app, 20), Ui.dp(app, 6));
        sw.addView(Ui.text(app, "Только товары со скидкой", 16, Ui.TEXT, false), Ui.weight(1));
        com.google.android.material.switchmaterial.SwitchMaterial s = new com.google.android.material.switchmaterial.SwitchMaterial(app);
        s.setChecked(onlyDiscount);
        s.setOnCheckedChangeListener((v, on) -> { onlyDiscount = on; app.render(); });
        sw.addView(s);
        c.addView(sw);
        LinearLayout btns = Ui.row(app);
        btns.setPadding(Ui.dp(app, 20), Ui.dp(app, 16), Ui.dp(app, 20), 0);
        btns.addView(Ui.button(app, "Сбросить", null, Ui.Kind.TONAL, v -> { loc = null; sort = 0; onlyDiscount = false; ref[0].dismiss(); app.render(); }), Ui.weight(1));
        btns.addView(Ui.space(app, 0), new LinearLayout.LayoutParams(Ui.dp(app, 10), 1));
        btns.addView(Ui.button(app, "Показать", null, Ui.Kind.PRIMARY, v -> ref[0].dismiss()), Ui.weight(1));
        c.addView(btns);
        ref[0] = Ui.sheet(app, c);
    }
}
