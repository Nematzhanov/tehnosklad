package ru.tehnosklad.screens;

import android.app.Dialog;
import android.widget.LinearLayout;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.tehnosklad.MainActivity;
import ru.tehnosklad.data.Model.Currency;
import ru.tehnosklad.ui.Ui;

/** Справочник валют: администратор обновляет курсы (ТЗ 5.10.2). Рубль не редактируется — его курс всегда 1. */
final class RatesDialog {
    private RatesDialog() {}

    static void show(MainActivity a) {
        List<Currency> list = new ArrayList<>();
        for (Currency c : a.repo.currencies()) if (!"RUB".equals(c.code)) list.add(c);
        if (list.isEmpty()) { a.toast("Справочник валют не загружен"); return; }

        LinearLayout box = Ui.col(a);
        Map<Currency, Ui.Field> fields = new LinkedHashMap<>();
        for (Currency c : list) {
            Ui.Field f = new Ui.Field(a, c.name + " (" + c.code + "), ₽", rate(c.rate), null,
                    c.updatedOn == null ? null : "обновлён " + Ui.date(c.updatedOn), Ui.Field.number());
            box.addView(Ui.margins(f.view, a, 0, fields.isEmpty() ? 0 : 16, 0, 0));
            fields.put(c, f);
        }
        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(a, "Курсы валют", null, box, "Отмена", "Сохранить", Ui.Kind.PRIMARY, () -> {
            Map<String, Double> changed = new LinkedHashMap<>();
            for (Map.Entry<Currency, Ui.Field> e : fields.entrySet()) {
                Ui.Field f = e.getValue();
                f.error(null);
                BigDecimal v;
                try { v = new BigDecimal(f.value().replace(',', '.').replace(" ", "").replace(" ", "")); }
                catch (NumberFormatException ex) { f.error("Введите число"); return false; }
                if (v.signum() <= 0) { f.error("Курс больше нуля"); return false; }
                if (v.scale() > 4) { f.error("Не больше 4 знаков после запятой"); return false; }
                if (v.compareTo(new BigDecimal("999999.9999")) > 0) { f.error("Слишком большой курс"); return false; }
                if (v.compareTo(BigDecimal.valueOf(e.getKey().rate)) != 0) changed.put(e.getKey().code, v.doubleValue());
            }
            if (changed.isEmpty()) { d[0].dismiss(); return false; }
            a.task("Сохраняем курсы…", () -> {
                for (Map.Entry<String, Double> c : changed.entrySet()) a.repo.setRate(c.getKey(), c.getValue());
                return null;
            }, r -> {
                d[0].dismiss();
                a.render();
                a.toast(changed.size() == 1 ? "Курс " + changed.keySet().iterator().next() + " обновлён" : "Курсы обновлены");
            });
            return false;
        });
    }

    /** Курс без лишних нулей и без пробелов между разрядами: «82,5», «11,4». */
    private static String rate(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
