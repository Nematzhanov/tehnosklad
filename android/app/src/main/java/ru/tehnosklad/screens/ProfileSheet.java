package ru.tehnosklad.screens;

import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import ru.tehnosklad.MainActivity;
import ru.tehnosklad.data.Model.User;
import ru.tehnosklad.ui.Ui;

/** Профиль пользователя: роль, настройки, вход в администрирование, выход. */
final class ProfileSheet {
    private ProfileSheet() {}

    static void show(MainActivity a) {
        User u = a.user;
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);

        LinearLayout head = Ui.row(a);
        TextView ava = Ui.text(a, u.initials(), 20, Color.WHITE, true);
        ava.setGravity(Gravity.CENTER);
        ava.setBackground(Ui.round(Ui.BLUE, 999, a));
        head.addView(ava, new LinearLayout.LayoutParams(Ui.dp(a, 56), Ui.dp(a, 56)));
        LinearLayout who = Ui.col(a);
        who.addView(Ui.text(a, u.name, 19, Ui.TEXT, true));
        who.addView(Ui.margins(Ui.text(a, "@" + u.login, 13, Ui.SUBTLE, false), a, 0, 3, 0, 0));
        LinearLayout.LayoutParams wl = Ui.weight(1);
        wl.leftMargin = Ui.dp(a, 14);
        head.addView(who, wl);
        c.addView(head);

        boolean adm = u.isAdmin();
        LinearLayout role = Ui.row(a);
        role.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        role.setBackground(Ui.round(adm ? Ui.BLUE_BG : Ui.BG, 18, a));
        role.addView(Ui.icon(a, adm ? "shield_person" : "badge", 24, adm ? Ui.BLUE_DARK : Ui.MUTED));
        LinearLayout rt = Ui.col(a);
        rt.addView(Ui.text(a, u.role.title, 15, Ui.TEXT, true));
        LinearLayout.LayoutParams rl = Ui.weight(1);
        rl.leftMargin = Ui.dp(a, 12);
        role.addView(rt, rl);
        c.addView(Ui.margins(role, a, 0, 16, 0, 0));

        final BottomSheetDialog[] ref = new BottomSheetDialog[1];
        if (adm) {
            LinearLayout users = Ui.row(a);
            users.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12));
            users.setBackground(Ui.pressable(Ui.BLUE, 18, a));
            users.addView(Ui.iconTile(a, "group", Color.WHITE, 0x33FFFFFF, 34, 10));
            LinearLayout ut = Ui.col(a);
            ut.addView(Ui.text(a, "Пользователи", 15, Color.WHITE, true));
            int off = 0; for (User x : a.repo.users()) if (!x.active) off++;
            ut.addView(Ui.margins(Ui.text(a, Ui.plural(a.repo.users().size(), "сотрудник", "сотрудника", "сотрудников")
                    + (off > 0 ? " · доступ закрыт у " + off : ""), 12, 0xD9FFFFFF, false), a, 0, 2, 0, 0));
            LinearLayout.LayoutParams ul = Ui.weight(1);
            ul.leftMargin = Ui.dp(a, 12);
            users.addView(ut, ul);
            users.addView(Ui.icon(a, "chevron_right", 22, 0xB3FFFFFF));
            users.setOnClickListener(v -> { ref[0].dismiss(); a.push(new UsersScreen()); });
            c.addView(Ui.margins(users, a, 0, 12, 0, 0));
        }

        LinearLayout list = Ui.col(a);
        list.setBackground(Ui.round(Ui.BG, 18, a));
        list.setClipToOutline(true);
        list.addView(item(a, "key", "Сменить пароль", () -> { ref[0].dismiss(); PasswordDialog.show(a, false); }));
        if (adm) {
            list.addView(Ui.divider(a, 56));
            list.addView(item(a, "swap_horiz", "Курсы валют", () -> { ref[0].dismiss(); RatesDialog.show(a); }));
        }
        list.addView(Ui.divider(a, 56));
        list.addView(item(a, "info", "О приложении", () -> {
            ref[0].dismiss();
            Ui.dialog(a, "ТехноСклад " + ru.tehnosklad.BuildConfig.VERSION_NAME,
                    "Сервер " + ru.tehnosklad.data.ServerFinder.host(a.repo.base()),
                    null, null, "Понятно", Ui.Kind.PRIMARY, null);
        }));
        c.addView(Ui.margins(list, a, 0, 12, 0, 12));

        c.addView(Ui.button(a, "Выйти из аккаунта", "logout", Ui.Kind.DANGER, v -> {
            ref[0].dismiss();
            a.logout();
        }), Ui.matchW());
        ref[0] = Ui.sheet(a, c);
    }

    private static LinearLayout item(MainActivity a, String icon, String title, Runnable on) {
        LinearLayout r = Ui.listRow(a, Ui.iconTile(a, icon, Ui.BLUE, Ui.SURFACE, 32, 10), title, null, null, true, v -> on.run());
        r.setBackground(Ui.pressable(Ui.BG, 0, a));
        return r;
    }
}
