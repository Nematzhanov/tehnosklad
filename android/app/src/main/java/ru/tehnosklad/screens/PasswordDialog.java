package ru.tehnosklad.screens;

import android.app.Dialog;
import android.view.View;
import android.widget.LinearLayout;

import java.nio.charset.StandardCharsets;

import ru.tehnosklad.MainActivity;
import ru.tehnosklad.ui.Ui;

/**
 * Смена своего пароля. После входа по временному паролю (его выдаёт администратор) диалог
 * открывается сам и не закрывается, пока сотрудник не задаст свой пароль, — «Выйти» вместо «Отмена».
 */
public final class PasswordDialog {
    private PasswordDialog() {}

    public static void show(MainActivity a, boolean forced) {
        LinearLayout box = Ui.col(a);
        Ui.Field old = new Ui.Field(a, forced ? "Временный пароль" : "Текущий пароль", "", null, null, Ui.Field.password()).passwordToggle();
        Ui.Field nw = new Ui.Field(a, "Новый пароль", "", null, null, Ui.Field.password()).passwordToggle();
        Ui.Field again = new Ui.Field(a, "Повторите новый пароль", "", null, null, Ui.Field.password()).passwordToggle();
        old.edit.setId(View.generateViewId()); nw.edit.setId(View.generateViewId()); again.edit.setId(View.generateViewId());
        old.edit.setNextFocusForwardId(nw.edit.getId());
        nw.edit.setNextFocusForwardId(again.edit.getId());
        box.addView(old.view, Ui.matchW());
        box.addView(Ui.margins(nw.view, a, 0, 14, 0, 0));
        box.addView(Ui.margins(again.view, a, 0, 14, 0, 0));

        final Dialog[] d = new Dialog[1];
        d[0] = Ui.dialog(a, forced ? "Придумайте свой пароль" : "Смена пароля",
                forced ? "Вы вошли по временному паролю." : null,
                box, forced ? "Выйти" : "Отмена", "Сохранить", Ui.Kind.PRIMARY, () -> {
                    old.error(null); nw.error(null); again.error(null);
                    String o = old.edit.getText().toString(), n = nw.edit.getText().toString(), r = again.edit.getText().toString();
                    if (o.isEmpty()) { old.error("Введите пароль"); return false; }
                    if (n.length() < 8) { nw.error("Не меньше 8 символов"); return false; }
                    if (n.getBytes(StandardCharsets.UTF_8).length > 72) { nw.error("Слишком длинный пароль (макс. 72 байта)"); return false; }
                    if (!n.matches(".*[A-Za-zА-Яа-яЁё].*") || !n.matches(".*\\d.*")) { nw.error("Нужны и буквы, и цифры"); return false; }
                    if (n.equals(o)) { nw.error("Новый пароль совпадает со старым"); return false; }
                    if (!n.equals(r)) { again.error("Пароли не совпадают"); return false; }
                    a.task("Сохраняем пароль…", () -> { a.repo.changePassword(o, n); return null; }, x -> {
                        d[0].dismiss();
                        a.render();
                        a.toast("Пароль изменён");
                    }, err -> {
                        if (err.contains("Текущий пароль")) old.error(forced ? "Временный пароль указан неверно" : err); else nw.error(err);
                    });
                    return false; // диалог закроется, когда сервер подтвердит смену
                });
        if (forced) {
            d[0].setCancelable(false);
            d[0].setOnDismissListener(x -> { if (a.user != null && a.user.mustChangePassword) a.logout(); });
        }
    }
}
