package ru.tehnosklad.screens;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Arrays;

import ru.tehnosklad.MainActivity;
import ru.tehnosklad.data.Model;
import ru.tehnosklad.data.Model.Product;
import ru.tehnosklad.data.Repository;
import ru.tehnosklad.ui.Ui;

/** Базовый экран: строит своё дерево View заново при каждом render(). */
public abstract class Screen {
    public MainActivity app;
    private int savedScroll;

    public abstract View build();

    /** Название активного пункта нижней панели или null, если панель скрыта. */
    public String tab() { return null; }

    protected Repository repo() { return app.repo; }

    /** Прокручиваемая страница; положение прокрутки сохраняется между перерисовками. */
    protected ScrollView page(LinearLayout body, boolean withNav) {
        ScrollView s = new ScrollView(app);
        s.setFillViewport(true);
        s.setDefaultFocusHighlightEnabled(false); // иначе при вводе с клавиатуры весь экран закрашивается серым
        body.setPadding(body.getPaddingLeft(), Ui.dp(app, 8), body.getPaddingRight(), Ui.dp(app, withNav ? 110 : 32));
        s.addView(body);
        s.post(() -> s.scrollTo(0, savedScroll));
        s.getViewTreeObserver().addOnScrollChangedListener(() -> savedScroll = s.getScrollY());
        return s;
    }

    protected void resetScroll() { savedScroll = 0; }

    /** Крупный заголовок слева (HarmonyOS) и кнопки-иконки справа. */
    protected LinearLayout largeTitle(String title, View... actions) {
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 20), Ui.dp(app, 8), Ui.dp(app, 8), Ui.dp(app, 8));
        TextView t = Ui.fit(Ui.text(app, title, 30, Ui.TEXT, true), 22);
        r.addView(t, Ui.weight(1));
        for (View a : actions) r.addView(a);
        return r;
    }

    /** Шапка вложенного экрана: «назад», заголовок, действия. */
    protected LinearLayout navBar(String title, View... actions) {
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 4), Ui.dp(app, 4), Ui.dp(app, 8), Ui.dp(app, 4));
        r.addView(iconButton("arrow_back", "Назад", v -> app.back()));
        TextView t = Ui.oneLine(Ui.text(app, title == null ? "" : title, 20, Ui.TEXT, true));
        r.addView(t, Ui.weight(1));
        for (View a : actions) r.addView(a);
        return r;
    }

    protected TextView iconButton(String icon, String label, View.OnClickListener on) {
        TextView b = Ui.icon(app, icon, 24, Ui.MUTED);
        b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        b.setBackground(Ui.pressable(0x00FFFFFF, 999, app));
        b.setContentDescription(label);
        b.setOnClickListener(on);
        return b;
    }

    protected TextView sectionTitle(String s) {
        TextView t = Ui.semi(app, s, 13, Ui.SUBTLE);
        Ui.margins(t, app, 20, 20, 20, 8);
        return t;
    }

    /** Фото товара; пока оно грузится или если его нет — иконка категории на голубом фоне. */
    protected FrameLayout photo(Product p, int sizePx, float radiusDp, float iconSp) {
        FrameLayout f = new FrameLayout(app);
        f.setBackground(Ui.round(Ui.BLUE_BG, radiusDp, app));
        f.setClipToOutline(true);
        int ci = Math.max(0, Arrays.asList(Model.CATEGORIES).indexOf(p.category));
        TextView ph = Ui.icon(app, HomeScreen.CAT_ICONS[ci], iconSp, Ui.BLUE);
        f.addView(ph, new FrameLayout.LayoutParams(-1, -1));
        if (p.photo != null) {
            ImageView iv = new ImageView(app);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setContentDescription("Фото: " + p.name + " " + p.model);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            app.photos.show(p, iv, sizePx, () -> {
                ph.setVisibility(View.GONE);
                f.setBackground(Ui.round(Ui.SURFACE, radiusDp, app));
            });
        }
        return f;
    }

    protected View empty(String icon, String msg) {
        LinearLayout l = Ui.col(app);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(Ui.dp(app, 32), Ui.dp(app, 48), Ui.dp(app, 32), Ui.dp(app, 48));
        l.addView(Ui.icon(app, icon, 44, Ui.BORDER));
        TextView t = Ui.text(app, msg, 15, Ui.SUBTLE, false);
        t.setGravity(Gravity.CENTER);
        l.addView(Ui.margins(t, app, 0, 12, 0, 0));
        return l;
    }
}
