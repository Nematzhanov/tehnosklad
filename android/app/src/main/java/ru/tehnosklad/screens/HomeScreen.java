package ru.tehnosklad.screens;

import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Batch;
import ru.tehnosklad.ui.Ui;

public class HomeScreen extends Screen {
    public static final String[] CAT_ICONS = {"kitchen", "local_laundry_service", "tv", "blender"};

    private final List<TextView> names = new ArrayList<>();

    @Override public String tab() { return "Главная"; }

    @Override
    public View build() {
        LinearLayout b = Ui.col(app);
        names.clear();

        // поиск-капсула и аватар
        LinearLayout top = Ui.row(app);
        top.setPadding(Ui.dp(app, 16), Ui.dp(app, 4), Ui.dp(app, 6), Ui.dp(app, 4));
        top.setBackground(Ui.pressable(Ui.TINT, 999, app));
        top.setMinimumHeight(Ui.dp(app, 48));
        top.addView(Ui.icon(app, "search", 22, Ui.SUBTLE));
        top.addView(Ui.margins(Ui.text(app, "Поиск товаров", 16, Ui.SUBTLE, false), app, 12, 0, 0, 0), Ui.weight(1));
        TextView ava = Ui.semi(app, app.user.initials(), 14, Color.WHITE);
        ava.setGravity(Gravity.CENTER);
        ava.setBackground(new android.graphics.drawable.InsetDrawable(Ui.round(Ui.BLUE, 999, app), Ui.dp(app, 6)));  // круг 36 dp, зона нажатия 48 dp
        ava.setContentDescription("Профиль");
        ava.setOnClickListener(v -> ProfileSheet.show(app));
        Ui.asButton(ava);
        top.addView(ava, new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        top.setOnClickListener(v -> app.push(new ProductsScreen(null, true)));
        b.addView(Ui.margins(top, app, 16, 4, 16, 0));

        b.addView(sectionTitle("Наличие по назначению"));
        LinearLayout grid = Ui.col(app);
        grid.setClipChildren(false);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = Ui.tileRow(app, categoryCard(r * 2), categoryCard(r * 2 + 1));
            row.setPadding(0, 0, 0, Ui.dp(app, 4));
            grid.addView(Ui.margins(row, app, 16, r == 0 ? 0 : 8, 16, 0));
        }
        // названия категорий одного кегля: длинное слово уменьшается целиком, остальные — до того же размера
        grid.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            float size = Float.MAX_VALUE;
            for (TextView n : names) size = Math.min(size, Ui.wholeWordSize(n));
            for (TextView n : names) if (n.getTextSize() > size + 0.5f) {
                final float s = size; n.post(() -> n.setTextSize(TypedValue.COMPLEX_UNIT_PX, s));
            }
        });
        b.addView(grid);
        b.setClipChildren(false);

        if (app.user.canSeeSales()) {
            int n = 0; double money = 0;
            for (Model.Sale x : repo().todaySales()) if (!x.canceled) { n += x.quantity; money += x.total; }
            b.addView(sectionTitle(app.user.ownSalesOnly() ? "Мои продажи сегодня" : "Продажи сегодня"));
            LinearLayout sales = Ui.row(app);
            sales.setPadding(Ui.dp(app, 16), Ui.dp(app, 14), Ui.dp(app, 10), Ui.dp(app, 14));
            sales.setBackground(Ui.pressable(Ui.SURFACE, 18, app));
            sales.setElevation(Ui.dp(app, 2));
            sales.addView(Ui.iconTile(app, "storefront", Ui.GREEN, Ui.GREEN_BG, 40, 12));
            LinearLayout st = Ui.col(app);
            st.addView(Ui.fit(Ui.text(app, Ui.rub(money), 20, Ui.TEXT, true), 14));
            st.addView(Ui.margins(Ui.text(app, n == 0 ? "продаж пока нет" : n + " шт.", 13, Ui.SUBTLE, false), app, 0, 2, 0, 0));
            LinearLayout.LayoutParams sl = Ui.weight(1); sl.leftMargin = Ui.dp(app, 12);
            sales.addView(st, sl);
            sales.addView(Ui.icon(app, "chevron_right", 22, 0xFFC2C8D0));
            sales.setOnClickListener(v -> app.push(new ReportsScreen(ReportsScreen.SALES, false)));
            b.addView(Ui.margins(sales, app, 16, 0, 16, 0));
        }

        if (app.user.canSeeStockReports()) addAttention(b);

        double total = 0; int units = 0;
        for (Batch x : repo().batches()) { total += x.total(); units += x.quantity; }
        LinearLayout sum = Ui.card(app);
        sum.setPadding(Ui.dp(app, 18), Ui.dp(app, 16), Ui.dp(app, 18), Ui.dp(app, 20));
        sum.addView(Ui.text(app, "Итого в наличии", 14, Ui.MUTED, false));
        sum.addView(Ui.margins(Ui.fit(Ui.text(app, Ui.rub(total), 30, Ui.TEXT, true), 18), app, 0, 6, 0, 4));
        sum.addView(Ui.text(app, Ui.plural(units, "единица", "единицы", "единиц") + " · " + Ui.plural(repo().products().size(), "наименование", "наименования", "наименований"), 13, Ui.SUBTLE, false));
        b.addView(Ui.margins(sum, app, 16, 20, 16, 0));
        return page(b, true);
    }

    private void addAttention(LinearLayout b) {
        b.addView(sectionTitle("Требуют внимания"));

        int a1 = 0, a2 = 0;
        for (Batch x : repo().batches()) { if (x.quantity <= 0) continue; if (x.ageLevel() == 1) a1++; if (x.ageLevel() == 2) a2++; }
        // одна карточка на две строки: не два отдельных блока разной высоты
        LinearLayout card = Ui.card(app);
        card.addView(attention("hourglass_top", Ui.AMBER, Ui.AMBER_BG, a1, "партий на складе более года", false));
        card.addView(Ui.divider(app, 14));
        card.addView(attention("warning", Ui.RED, Ui.RED_BG, a2, "партий на складе более\u00A02\u00A0лет", true));
        b.addView(card);
    }

    private View categoryCard(int i) {
        String cat = Model.CATEGORIES[i];
        int q = 0, sk = 0; double s = 0; Set<String> models = new HashSet<>();
        for (Batch x : repo().batches()) {
            if (!x.product.category.equals(cat) || x.quantity <= 0) continue;
            q += x.quantity; s += x.total(); models.add(x.product.model);
            if (x.location.isWarehouse()) sk += x.quantity;
        }
        LinearLayout c = Ui.col(app);
        c.setPadding(Ui.dp(app, 16), Ui.dp(app, 16), Ui.dp(app, 16), Ui.dp(app, 18));
        c.setBackground(Ui.pressable(Ui.SURFACE, 20, app));
        c.setElevation(Ui.dp(app, 2));
        c.addView(Ui.iconTile(app, CAT_ICONS[i], Ui.BLUE, Ui.BLUE_BG, 40, 14));
        // остаток высоты — между иконкой и названием: числа и суммы соседних карточек стоят на одной линии
        c.addView(new android.widget.Space(app), new LinearLayout.LayoutParams(1, 0, 1));
        TextView name = Ui.semi(app, cat, 14, Ui.TEXT);
        name.setMaxLines(2);  // «Стиральные машины» переносится, а не обрезается
        names.add(name);
        c.addView(Ui.margins(name, app, 0, 12, 0, 2));
        c.addView(Ui.text(app, q + " шт.", 24, Ui.TEXT, true));
        c.addView(Ui.margins(Ui.text(app, "склад " + sk + " · зал " + (q - sk) + "\n" + Ui.rub(s), 12, Ui.SUBTLE, false), app, 0, 6, 0, 0));
        c.setOnClickListener(v -> app.push(new ProductsScreen(cat, false)));
        return c;
    }

    private View attention(String icon, int fg, int bg, int n, String label, boolean twoYears) {
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 14), 0, Ui.dp(app, 10), 0);
        r.setMinimumHeight(Ui.dp(app, 58));
        r.setBackground(Ui.pressable(Ui.SURFACE, 0, app));
        TextView pill = Ui.pill(app, "", fg, bg);
        pill.setText(Ui.withIcon(app, icon, String.valueOf(n)));
        r.addView(pill);
        LinearLayout.LayoutParams ll = Ui.weight(1); ll.leftMargin = Ui.dp(app, 12);
        r.addView(Ui.text(app, label, 15, Ui.TEXT, false), ll);
        r.addView(Ui.icon(app, "chevron_right", 22, 0xFFC2C8D0));
        r.setOnClickListener(v -> app.push(new ReportsScreen(ReportsScreen.AGED, twoYears)));
        return r;
    }
}
