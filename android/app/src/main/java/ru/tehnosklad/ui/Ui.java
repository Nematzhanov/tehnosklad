package ru.tehnosklad.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import ru.tehnosklad.R;

/** Токены Design Code и фабрика компонентов (вид HarmonyOS, поведение по Apple HIG). */
public final class Ui {
    private Ui() {}

    // цвета Design Code
    public static final int BLUE = 0xFF0A84FF, BLUE_DARK = 0xFF0066CC, BLUE_BG = 0xFFEAF4FF;
    // SUBTLE темнее прежнего 7A8494: мелкий серый текст (13 sp) давал контраст 3,5:1 вместо нужных 4,5:1
    public static final int TEXT = 0xFF111318, MUTED = 0xFF4B5563, SUBTLE = 0xFF667085, BORDER = 0xFFD9DDE3, DIVIDER = 0xFFEEF0F3;
    public static final int BG = 0xFFF5F7FA, SURFACE = 0xFFFFFFFF, TINT = 0x0D111318;
    public static final int RED = 0xFFC73535, RED_BG = 0xFFFDECEC, GREEN = 0xFF247A4A, GREEN_BG = 0xFFE8F5EE, AMBER = 0xFF9A6500, AMBER_BG = 0xFFFFF4DC;

    private static Typeface icons;
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /** Денежная сумма в рублях с двумя знаками после запятой (ТЗ 5.2.2): «26 242,50 ₽». */
    public static String rub(double v) { return amount(v) + " ₽"; }

    /** Число с двумя знаками после запятой и пробелами между разрядами: «787,76». */
    public static String amount(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(new Locale("ru", "RU"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(Math.round(v * 100) / 100.0);
    }

    /** Сумма для выгрузки в таблицу: «26242,50» — без пробелов, с запятой, как ждёт русский Excel. */
    public static String money(double v) {
        return String.format(new Locale("ru", "RU"), "%.2f", Math.round(v * 100) / 100.0);
    }

    /** Строка CSV для Excel: поля через «;», поле с ; " или переводом строки — в кавычках;
     *  текст, начинающийся с = + - @ \t \r (в том числе после пробелов), получает апостроф, чтобы Excel не принял его за формулу. */
    public static String csv(Object... cells) {
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) r.append(';');
            String s = cells[i] == null ? "" : cells[i].toString();
            if (cells[i] instanceof CharSequence && !s.isEmpty() && !s.matches("-?[\\d ,.]+")) {
                char first = s.charAt(0);
                int k = 0;
                while (k < s.length() && Character.isWhitespace(s.charAt(k))) k++;
                boolean dangerous = "=+-@\t\r".indexOf(first) >= 0
                        || (k < s.length() && "=+-@".indexOf(s.charAt(k)) >= 0);
                if (dangerous) s = "'" + s;
            }
            if (s.matches("(?s).*[;\"\\r\\n].*")) s = '"' + s.replace("\"", "\"\"") + '"';
            r.append(s);
        }
        return r.append("\r\n").toString();
    }

    /**
     * Однострочный текст уменьшается, пока не поместится по ширине: длинные суммы с копейками
     * при крупном шрифте телефона не обрезаются многоточием.
     */
    public static TextView fit(TextView t, float minSp) {
        t.setMaxLines(1); // не setSingleLine: он сбрасывает минимальную высоту кнопок и полей
        t.setEllipsize(null);
        t.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            float avail = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
            if (avail <= 0) return;
            float px = t.getTextSize();
            float min = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minSp, t.getResources().getDisplayMetrics());
            android.text.TextPaint paint = new android.text.TextPaint(t.getPaint());
            CharSequence s = t.getText(); // с учётом значка-лигатуры в начале кнопки
            while (px > min && android.text.Layout.getDesiredWidth(s, paint) > avail) { px -= 1; paint.setTextSize(px); }
            final float size = px;
            if (size < t.getTextSize()) t.post(() -> t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size));
        });
        return t;
    }

    public static String num(double v, int digits) {
        NumberFormat f = NumberFormat.getNumberInstance(new Locale("ru", "RU"));
        f.setMaximumFractionDigits(digits);
        return f.format(v);
    }

    public static String date(LocalDate d) { return d.format(DATE); }

    public static String plural(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        if (m10 == 1 && m100 != 11) return n + " " + one;
        if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return n + " " + few;
        return n + " " + many;
    }

    // ---------------------------------------------------------------- фоны
    public static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static Drawable pressable(int color, float radiusDp, Context c) {
        GradientDrawable mask = round(Color.BLACK, radiusDp, c);
        return new RippleDrawable(ColorStateList.valueOf(0x1A111318), round(color, radiusDp, c), mask);
    }

    // ---------------------------------------------------------------- текст
    /** Русская типографика: короткое слово («с», «в», «М» в модели) и число не отрываются от соседнего слова («зал 20», «5 шт.»). */
    public static String typo(String s) {
        s = s.replaceAll("(?<![\\p{L}\\p{N}])([\\p{L}\\p{N}]{1,2}) (?=\\S)", "$1\u00A0");
        s = s.replaceAll("(\\p{L}) (?=\\p{N}{1,3}(?![\\p{N}.,:]))", "$1\u00A0"); // «зал 20», но не «поступил 14.01.2025»
        return s.replaceAll("(\\p{N}) (?=\\p{L})", "$1\u00A0");
    }

    /** Кегль, при котором самое длинное слово помещается в строку целиком, а не рвётся посередине («Холодильник/и»). */
    public static float wholeWordSize(TextView t) {
        float size = t.getTextSize();
        int w = t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight();
        if (w <= 0) return size;
        float longest = 0;
        for (String word : t.getText().toString().split("\\s+")) longest = Math.max(longest, t.getPaint().measureText(word));
        return longest > w ? (float) Math.floor(size * w / longest) : size;
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s instanceof String ? typo((String) s) : s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static TextView semi(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, false);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    public static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    public static TextView icon(Context c, String name, float sp, int color) {
        if (icons == null) icons = ResourcesCompat.getFont(c, R.font.icons);
        TextView t = new TextView(c);
        t.setTypeface(icons);
        t.setText(name);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    /** Текст с иконкой-лигатурой впереди; иконка стоит по центру строки, а не на базовой линии. */
    public static CharSequence withIcon(Context c, String iconName, String label) {
        if (icons == null) icons = ResourcesCompat.getFont(c, R.font.icons);
        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder(iconName);
        s.setSpan(new IconSpan(icons, 1.25f), 0, iconName.length(), 0);
        s.append("  ").append(label);
        return s;
    }

    /** Глиф шрифта иконок внутри текста. Обычный TypefaceSpan садит его на базовую линию, и он висит выше цифр и букв. */
    private static final class IconSpan extends android.text.style.ReplacementSpan {
        private final Typeface face;
        private final float scale;

        IconSpan(Typeface face, float scale) { this.face = face; this.scale = scale; }

        private android.text.TextPaint iconPaint(android.graphics.Paint text) {
            android.text.TextPaint p = new android.text.TextPaint(text);
            p.setTypeface(face);
            p.setTextSize(text.getTextSize() * scale);
            return p;
        }

        @Override public int getSize(android.graphics.Paint paint, CharSequence text, int start, int end, android.graphics.Paint.FontMetricsInt fm) {
            android.text.TextPaint ip = iconPaint(paint);
            if (fm != null) {  // строка не ниже иконки, поставленной по центру текста
                paint.getFontMetricsInt(fm);
                android.graphics.Paint.FontMetricsInt im = ip.getFontMetricsInt();
                int center = (fm.ascent + fm.descent) / 2, half = (im.descent - im.ascent + 1) / 2;
                fm.ascent = Math.min(fm.ascent, center - half);
                fm.descent = Math.max(fm.descent, center + half);
                fm.top = Math.min(fm.top, fm.ascent);
                fm.bottom = Math.max(fm.bottom, fm.descent);
            }
            return Math.round(ip.measureText(text, start, end));
        }

        @Override public void draw(android.graphics.Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                                   android.graphics.Paint paint) {
            android.text.TextPaint ip = iconPaint(paint);
            android.graphics.Paint.FontMetrics tm = paint.getFontMetrics(), im = ip.getFontMetrics();
            float center = y + (tm.ascent + tm.descent) / 2;
            canvas.drawText(text, start, end, x, center - (im.ascent + im.descent) / 2, ip);
        }
    }

    /** Иконка в цветном скруглённом квадрате. */
    public static TextView iconTile(Context c, String name, int fg, int bg, int sizeDp, float radius) {
        TextView t = icon(c, name, sizeDp * 0.55f, fg);
        t.setBackground(round(bg, radius, c));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    // ---------------------------------------------------------------- раскладка
    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams wrap() { return lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    public static LinearLayout.LayoutParams matchW() { return lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    public static LinearLayout.LayoutParams weight(float w) { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w); }

    public static <T extends View> T margins(T v, Context c, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        LinearLayout.LayoutParams m = p instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) p : matchW();
        m.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        v.setLayoutParams(m);
        return v;
    }

    public static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(lp(1, dp(c, hDp)));
        return v;
    }

    public static View divider(Context c, int insetLeft) {
        View v = new View(c);
        v.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1)));
        p.leftMargin = dp(c, insetLeft);
        v.setLayoutParams(p);
        return v;
    }

    /** Плитка-показатель: подпись сверху, значение внизу — в ряду плиток значения стоят на одной линии. */
    public static LinearLayout statTile(Context c, String label, String value, int color) {
        LinearLayout t = col(c);
        t.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        t.setBackground(round(SURFACE, 20, c));
        t.setElevation(dp(c, 2));
        t.addView(text(c, label, 13, SUBTLE, false));
        t.addView(new android.widget.Space(c), new LinearLayout.LayoutParams(1, 0, 1));  // Space, не View: View забирает всю доступную высоту
        TextView v = fit(text(c, value, STAT_VALUE_SP, color, true), STAT_MIN_SP);
        v.setTag(STAT_VALUE);
        t.addView(margins(v, c, 0, 6, 0, 0));
        return t;
    }

    private static final String STAT_VALUE = "stat-value";
    private static final float STAT_VALUE_SP = 24, STAT_MIN_SP = 14;

    /** Ряд карточек одной ширины и высоты: если подпись переносится в одной, остальные вытягиваются до неё. */
    public static LinearLayout tileRow(Context c, View... tiles) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setClipChildren(false);  // иначе тень карточек обрезается снизу
        r.setClipToPadding(false);
        // у всех детей высота match_parent: только тогда LinearLayout берёт высоту ряда по самой высокой карточке
        for (int i = 0; i < tiles.length; i++) {
            if (i > 0) r.addView(new android.widget.Space(c), new LinearLayout.LayoutParams(dp(c, 12), LinearLayout.LayoutParams.MATCH_PARENT));
            r.addView(tiles[i], new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }
        // числа плиток одного кегля: если длинная сумма ужалась под ширину, короткое число уменьшается до неё
        r.addOnLayoutChangeListener((v, l, t, rt, b, ol, ot, or, ob) -> {
            // сумма не влезает даже мелким кеглем (крупный шрифт в системе) — плитки встают одна под другой, а не теряют «₽»
            if (r.getOrientation() == LinearLayout.HORIZONTAL) for (View tile : tiles) {
                View x = tile.findViewWithTag(STAT_VALUE);
                if (!(x instanceof TextView) || x.getWidth() <= 0) continue;
                TextView tv = (TextView) x;
                android.text.TextPaint p = new android.text.TextPaint(tv.getPaint());
                p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, STAT_MIN_SP, tv.getResources().getDisplayMetrics()));
                if (android.text.Layout.getDesiredWidth(tv.getText(), p) > tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight()) {
                    r.post(() -> {
                        r.setOrientation(LinearLayout.VERTICAL);
                        for (int i = 0; i < r.getChildCount(); i++) {
                            View ch = r.getChildAt(i);
                            boolean gap = ch instanceof android.widget.Space;
                            ch.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                                    gap ? dp(c, 12) : LinearLayout.LayoutParams.WRAP_CONTENT));
                            View y = ch.findViewWithTag(STAT_VALUE);
                            if (y instanceof TextView) ((TextView) y).setTextSize(TypedValue.COMPLEX_UNIT_SP, STAT_VALUE_SP);
                        }
                    });
                    return;
                }
            }
            float min = Float.MAX_VALUE;
            for (View tile : tiles) {
                View x = tile.findViewWithTag(STAT_VALUE);
                if (x instanceof TextView) min = Math.min(min, ((TextView) x).getTextSize());
            }
            for (View tile : tiles) {
                View x = tile.findViewWithTag(STAT_VALUE);
                if (x instanceof TextView && ((TextView) x).getTextSize() > min) {
                    final TextView y = (TextView) x; final float m = min;
                    y.post(() -> y.setTextSize(TypedValue.COMPLEX_UNIT_PX, m));
                }
            }
        });
        return r;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(SURFACE, 20, c));
        l.setElevation(dp(c, 2));
        l.setClipToOutline(true);
        return margins(l, c, 16, 0, 16, 0);
    }

    // ---------------------------------------------------------------- кнопки
    public enum Kind { PRIMARY, TONAL, DANGER, OK, TEXT }

    public static TextView button(Context c, String label, String iconName, Kind k, View.OnClickListener on) {
        int bg, fg;
        switch (k) {
            case PRIMARY: bg = BLUE; fg = Color.WHITE; break;
            case DANGER: bg = RED_BG; fg = RED; break;
            case OK: bg = GREEN_BG; fg = GREEN; break;
            // подпись на светлом фоне — тёмный оттенок фирменного синего (контраст 5,6:1; у чистого BLUE 3,7:1)
            case TEXT: bg = Color.TRANSPARENT; fg = BLUE_DARK; break;
            default: bg = TINT; fg = BLUE_DARK;
        }
        TextView t = semi(c, label, 16, fg);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 50));
        t.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        t.setBackground(pressable(bg, 999, c));
        if (iconName != null) t.setText(withIcon(c, iconName, label));
        t.setOnClickListener(on);
        t.setClickable(true);
        t.setFocusable(true);
        return asButton(t);
    }

    /** TalkBack читает TextView с нажатием как «кнопка», а не как простой текст. */
    public static <T extends View> T asButton(T v) {
        androidx.core.view.ViewCompat.setAccessibilityDelegate(v, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return v;
    }

    /** Фон остаётся прежним по виду, а зона нажатия вытянута по высоте до 48 dp (Material). */
    private static Drawable withTouchInset(Drawable d, int insetPx) {
        return new android.graphics.drawable.InsetDrawable(d, 0, insetPx, 0, insetPx);
    }

    /** Узкие поля у кнопок диалога: «Переместить» помещается целиком, без уменьшения шрифта. */
    private static TextView slim(TextView t) { int p = dp(t.getContext(), 8); t.setPadding(p, 0, p, 0); return t; }

    /** Ряд, который переносится на следующую строку, когда не хватает ширины (капсулы, цена со старой ценой). */
    public static ViewGroup flow(Context c) {
        com.google.android.material.chip.ChipGroup g = new com.google.android.material.chip.ChipGroup(c);
        g.setChipSpacingHorizontal(dp(c, 6));
        g.setChipSpacingVertical(0);  // у капсулы 4 dp невидимой зоны нажатия сверху и снизу: видимый промежуток те же 8 dp, что был 6
        return g;
    }

    public static TextView chip(Context c, String label, boolean on, View.OnClickListener l) {
        TextView t = semi(c, label, 14, on ? Color.WHITE : MUTED);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(dp(c, 48));  // видимая капсула 40 dp, зона нажатия 48 dp
        t.setBackground(withTouchInset(pressable(on ? BLUE : TINT, 999, c), dp(c, 4)));
        t.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));  // после фона: InsetDrawable при установке подменяет отступы своими
        t.setSelected(on);
        t.setOnClickListener(l);
        return asButton(t);
    }

    public static TextView pill(Context c, String label, int fg, int bg) {
        TextView t = semi(c, label, 12, fg);
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        t.setBackground(round(bg, 999, c));
        return t;
    }

    /** Прокрутить ленту чипов так, чтобы выбранный был виден (после перерисовки лента начинается с начала). */
    public static void reveal(HorizontalScrollView hs, View selected) {
        hs.post(() -> {
            int pad = dp(hs.getContext(), 16);
            if (selected.getRight() + pad > hs.getWidth()) hs.scrollTo(selected.getRight() + pad - hs.getWidth(), 0);
        });
    }

    public static HorizontalScrollView hscroll(Context c, LinearLayout inner) {
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipToPadding(false);
        h.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        h.addView(inner);
        return h;
    }

    /** Сегментированный переключатель-капсула на 2–4 варианта. */
    public static LinearLayout segmented(Context c, String[] items, int selected, java.util.function.IntConsumer on) {
        LinearLayout r = row(c);
        r.setPadding(dp(c, 3), 0, dp(c, 3), 0);
        r.setBackground(round(TINT, 999, c));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView t = semi(c, items[i], items.length > 2 ? 13 : 14, i == selected ? TEXT : MUTED);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setMinHeight(dp(c, 48));  // видимая капсула 38 dp, зона нажатия 48 dp
            if (i == selected) { t.setBackground(withTouchInset(round(SURFACE, 999, c), dp(c, 5))); t.setElevation(dp(c, 1)); }
            else t.setBackground(withTouchInset(new ColorDrawable(Color.TRANSPARENT), dp(c, 5)));
            t.setPadding(dp(c, 6), 0, dp(c, 6), 0);
            t.setSelected(i == selected);
            asButton(t);
            t.setOnClickListener(v -> on.accept(idx));
            r.addView(t, weight(1));
        }
        return margins(r, c, 16, 0, 16, 0);
    }

    // ---------------------------------------------------------------- поля
    public static class Field {
        public final LinearLayout view;
        public final EditText edit;
        private final TextView hint;
        private String hintText;

        public Field(Context c, String label, String value, String placeholder, String help, int inputType) {
            view = col(c);
            view.addView(margins(semi(c, label, 13, MUTED), c, 4, 0, 4, 6));
            edit = new EditText(c);
            edit.setText(value);
            edit.setHint(placeholder);
            edit.setHintTextColor(SUBTLE);
            edit.setTextColor(TEXT);
            edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            edit.setSingleLine(true);
            edit.setInputType(inputType);
            edit.setPadding(dp(c, 16), 0, dp(c, 16), 0);
            edit.setMinHeight(dp(c, 52));
            edit.setBackground(round(TINT, 14, c));
            view.addView(edit, matchW());
            hintText = help;
            hint = text(c, help == null ? "" : help, 12, SUBTLE, false);
            hint.setVisibility(help == null ? View.GONE : View.VISIBLE);
            view.addView(margins(hint, c, 4, 6, 4, 0));
        }

        public String value() { return edit.getText().toString().trim(); }

        public void error(String msg) {
            Context c = view.getContext();
            if (msg == null) {
                GradientDrawable g = round(TINT, 14, c);
                edit.setBackground(g);
                hint.setText(hintText == null ? "" : hintText);
                hint.setTextColor(SUBTLE);
                hint.setVisibility(hintText == null ? View.GONE : View.VISIBLE);
            } else {
                GradientDrawable g = round(TINT, 14, c);
                g.setStroke(dp(c, 2), RED);
                edit.setBackground(g);
                hint.setText(msg);
                hint.setTextColor(RED);
                hint.setVisibility(View.VISIBLE);
            }
        }

        /** Сменить подсказку под полем (например, «доступно N шт.» после выбора партии). */
        public void help(String s) {
            hintText = s;
            hint.setText(s == null ? "" : s);
            hint.setTextColor(SUBTLE);
            hint.setVisibility(s == null ? View.GONE : View.VISIBLE);
        }

        /** Кнопка-глаз справа в поле пароля: показать или скрыть введённое. */
        public Field passwordToggle() {
            Context c = view.getContext();
            int at = view.indexOfChild(edit);
            view.removeView(edit);
            FrameLayout box = new FrameLayout(c);
            box.addView(edit, new FrameLayout.LayoutParams(-1, -2));
            edit.setPadding(dp(c, 16), 0, dp(c, 52), 0);
            TextView eye = icon(c, "visibility", 22, SUBTLE);
            eye.setContentDescription("Показать пароль");
            eye.setFocusable(false); // клавиша «Далее» переходит к следующему полю, а не к кнопке-глазу
            eye.setOnClickListener(v -> {
                boolean hidden = (edit.getInputType() & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD;
                int pos = edit.getSelectionEnd();
                edit.setInputType(InputType.TYPE_CLASS_TEXT
                        | (hidden ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                edit.setTypeface(Typeface.DEFAULT);
                edit.setMinHeight(dp(c, 52)); // смена типа ввода сбрасывает высоту поля до одной строки
                edit.setSelection(Math.max(0, pos));
                eye.setText(hidden ? "visibility_off" : "visibility");
                eye.setContentDescription(hidden ? "Скрыть пароль" : "Показать пароль");
            });
            box.addView(eye, new FrameLayout.LayoutParams(dp(c, 48), dp(c, 52), Gravity.END | Gravity.CENTER_VERTICAL));
            view.addView(box, at, matchW());
            return this;
        }

        public static int number() { return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL; }
        public static int plain() { return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; }
        public static int password() { return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD; }
    }

    /** Поле-выбор: по нажатию открывает список вариантов. */
    public static class Picker {
        public final LinearLayout view;
        private final TextView value;
        public int index;
        private final String[] items;

        public Picker(Activity a, String label, String[] items, int selected, Runnable onChange) {
            this.items = items;
            this.index = selected;
            view = col(a);
            view.addView(margins(semi(a, label, 13, MUTED), a, 4, 0, 4, 6));
            LinearLayout box = row(a);
            box.setPadding(dp(a, 16), 0, dp(a, 12), 0);
            box.setMinimumHeight(dp(a, 52));
            box.setBackground(pressable(TINT, 14, a));
            value = text(a, "", 16, TEXT, false);
            value.setText(twoLine(a, items[selected]));
            value.setMaxLines(3);  // длинное название места не обрезается на полуслове
            value.setEllipsize(TextUtils.TruncateAt.END);
            value.setPadding(0, dp(a, 10), 0, dp(a, 10));
            box.addView(value, weight(1));
            box.addView(icon(a, "chevron_right", 20, SUBTLE));
            box.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(a)
                    .setTitle(label)
                    .setBackground(round(SURFACE, 24, a)) // скругление как у остальных диалогов
                    .setSingleChoiceItems(items, index, (d, which) -> {
                        index = which;
                        value.setText(twoLine(a, items[which]));
                        d.dismiss();
                        if (onChange != null) onChange.run();
                    }).show());
            view.addView(box, matchW());
        }

        public String value() { return items[index]; }

        /** «Склад\nподробности»: вторая строка серая и мельче. */
        private static CharSequence twoLine(Context c, String s) {
            s = typo(s);
            int n = s.indexOf('\n');
            if (n < 0) return s;
            android.text.SpannableString sp = new android.text.SpannableString(s);
            sp.setSpan(new android.text.style.ForegroundColorSpan(SUBTLE), n, s.length(), 0);
            sp.setSpan(new android.text.style.AbsoluteSizeSpan(14, true), n, s.length(), 0);
            return sp;
        }
    }

    // ---------------------------------------------------------------- диалоги
    /** Диалог по центру в стиле iOS/HarmonyOS: заголовок, текст, две кнопки-капсулы. */
    public static Dialog dialog(Activity a, String title, String message, View extra,
                                String cancel, String ok, Kind okKind, DialogAction onOk) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = col(a);
        box.setPadding(dp(a, 24), dp(a, 24), dp(a, 24), dp(a, 20));
        box.setBackground(round(SURFACE, 28, a));
        TextView t = text(a, title, 20, TEXT, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t, matchW());
        if (message != null) {
            TextView m = text(a, message, 15, MUTED, false);
            m.setGravity(Gravity.CENTER);
            box.addView(margins(m, a, 0, 10, 0, 0));
        }
        if (extra != null) box.addView(margins(extra, a, 0, 16, 0, 0));
        LinearLayout btns = row(a);
        if (cancel != null) {
            btns.addView(fit(slim(button(a, cancel, null, Kind.TONAL, v -> d.dismiss())), 12), weight(1));
            btns.addView(space(a, 0), lp(dp(a, 10), 1));
        }
        // надпись на кнопке уменьшается, а не переносится по слогам («Применит-ь») при крупном шрифте
        btns.addView(fit(slim(button(a, ok, null, okKind, v -> { if (onOk == null || onOk.run()) d.dismiss(); })), 12), weight(1));
        box.addView(margins(btns, a, 0, 22, 0, 0));
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - dp(a, 48), dp(a, 380)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        d.show();
        return d;
    }

    public interface DialogAction { boolean run(); }

    /** Нижний лист со скруглёнными углами. */
    public static com.google.android.material.bottomsheet.BottomSheetDialog sheet(Activity a, View content) {
        com.google.android.material.bottomsheet.BottomSheetDialog s = new com.google.android.material.bottomsheet.BottomSheetDialog(a);
        LinearLayout box = col(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SURFACE);
        float r = dp(a, 28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        box.setPadding(0, dp(a, 10), 0, dp(a, 24));
        View grab = new View(a);
        grab.setBackground(round(BORDER, 2, a));
        LinearLayout.LayoutParams gp = lp(dp(a, 36), dp(a, 4));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = dp(a, 14);
        box.addView(grab, gp);
        box.addView(content, matchW());
        android.widget.ScrollView sc = new android.widget.ScrollView(a);
        sc.addView(box);
        s.setContentView(sc);
        View parent = (View) sc.getParent();
        if (parent != null) parent.setBackgroundColor(Color.TRANSPARENT);
        s.show();
        return s;
    }

    /** Строка списка: иконка, заголовок, подпись, правая часть и стрелка. */
    public static LinearLayout listRow(Context c, View lead, String title, String sub, View trailing, boolean chevron, View.OnClickListener on) {
        LinearLayout r = row(c);
        r.setPadding(dp(c, 16), dp(c, 12), dp(c, 12), dp(c, 12));
        r.setMinimumHeight(dp(c, 56));
        if (lead != null) { r.addView(lead); r.addView(space(c, 0), lp(dp(c, 12), 1)); }
        LinearLayout mid = col(c);
        TextView t = text(c, title, 16, TEXT, false);
        mid.addView(t); // без ограничения строк: длинное имя с моделью переносится, а не обрезается
        if (sub != null) {
            TextView s = text(c, sub, 13, SUBTLE, false);
            mid.addView(margins(s, c, 0, 3, 0, 0));
        }
        r.addView(mid, weight(1));
        if (trailing != null) r.addView(trailing);
        if (chevron) r.addView(icon(c, "chevron_right", 22, 0xFFC2C8D0));
        if (on != null) { r.setBackground(pressable(SURFACE, 0, c)); r.setOnClickListener(on); }
        return r;
    }

    public static FrameLayout.LayoutParams frame(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }
}
