package ru.tehnosklad.screens;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

import ru.tehnosklad.data.Model.Role;
import ru.tehnosklad.data.Model.User;
import ru.tehnosklad.ui.Ui;

/** Администрирование: роли, пароли, доступ и учётные записи сотрудников. */
public class UsersScreen extends Screen {

    @Override
    public View build() {
        if (!app.isAdmin()) return empty("block", "Раздел доступен только администратору");
        LinearLayout b = Ui.col(app);
        b.addView(navBar("Пользователи", iconButton("person_add", "Новый сотрудник", v -> addUser())));

        List<User> act = new ArrayList<>(), off = new ArrayList<>();
        for (User u : repo().users()) (u.active ? act : off).add(u);

        LinearLayout sum = Ui.tileRow(app, Ui.statTile(app, "Активны", String.valueOf(act.size()), Ui.TEXT),
                Ui.statTile(app, "Доступ закрыт", String.valueOf(off.size()), Ui.RED));
        sum.setPadding(Ui.dp(app, 16), Ui.dp(app, 8), Ui.dp(app, 16), Ui.dp(app, 4));
        b.addView(sum);

        b.addView(sectionTitle("Активные"));
        b.addView(group(act));
        if (!off.isEmpty()) {
            b.addView(sectionTitle("Доступ закрыт"));
            b.addView(group(off));
        }
        return page(b, false);
    }

    private View group(List<User> users) {
        LinearLayout card = Ui.card(app);
        for (int i = 0; i < users.size(); i++) {
            User u = users.get(i);
            if (i > 0) card.addView(Ui.divider(app, 68));
            boolean me = u.id == app.user.id;
            LinearLayout row = Ui.listRow(app, avatar(u, 40), u.name + (me ? " (вы)" : ""),
                    "@" + u.login + "\n" + (u.active ? u.lastSeen : "доступ закрыт"), null, true, v -> userSheet(u));
            // роль — под именем, а не справа: при крупном шрифте имя и дата входа не обрезаются
            LinearLayout.LayoutParams lp = Ui.wrap(); lp.topMargin = Ui.dp(app, 6);
            ((LinearLayout) row.getChildAt(2)).addView(rolePill(u.role), lp);
            card.addView(row);
        }
        return card;
    }

    private TextView avatar(User u, int size) {
        TextView a = Ui.text(app, u.initials(), size * 0.36f, u.active ? Color.WHITE : Ui.SUBTLE, true);
        a.setGravity(Gravity.CENTER);
        a.setBackground(Ui.round(u.active ? Ui.BLUE : Ui.BORDER, 999, app));
        a.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(app, size), Ui.dp(app, size)));
        return a;
    }

    private TextView rolePill(Role r) {
        switch (r) {
            case ADMIN: return Ui.pill(app, r.title, Ui.BLUE_DARK, Ui.BLUE_BG);
            case MANAGER: return Ui.pill(app, r.title, Ui.GREEN, Ui.GREEN_BG);
            case KEEPER: return Ui.pill(app, r.title, Ui.AMBER, Ui.AMBER_BG);
            default: return Ui.pill(app, r.title, Ui.MUTED, 0xFFF1F3F6);
        }
    }

    private void userSheet(User u) {
        boolean me = u.id == app.user.id;
        final BottomSheetDialog[] ref = new BottomSheetDialog[1];
        LinearLayout c = Ui.col(app);
        LinearLayout head = Ui.row(app);
        head.setPadding(Ui.dp(app, 24), 0, Ui.dp(app, 24), Ui.dp(app, 8));
        head.addView(avatar(u, 56));
        LinearLayout who = Ui.col(app);
        who.addView(Ui.text(app, u.name, 19, Ui.TEXT, true));
        who.addView(Ui.margins(Ui.text(app, "@" + u.login + " · " + (u.active ? u.lastSeen : "доступ закрыт"), 13, Ui.SUBTLE, false), app, 0, 3, 0, 0));
        LinearLayout.LayoutParams wl = Ui.weight(1); wl.leftMargin = Ui.dp(app, 14);
        head.addView(who, wl);
        c.addView(head);

        c.addView(sectionTitle("Роль"));
        // роли — сетка капсул в две строки
        Role[] roles = Role.values();
        for (int start = 0; start < roles.length; start += 2) {
            LinearLayout row = Ui.row(app);
            row.setPadding(Ui.dp(app, 20), 0, Ui.dp(app, 20), Ui.dp(app, 8));
            for (int i = start; i < Math.min(start + 2, roles.length); i++) {
                Role r = roles[i];
                TextView ch = Ui.chip(app, r.title, u.role == r, v -> {
                    if (u.role == r) return;
                    ref[0].dismiss();
                    app.task("Меняем роль…", () -> { repo().setRole(u, r); return null; }, x -> {
                        app.render();
                        app.toast(u.shortName() + ": роль «" + r.title + "»");
                    });
                });
                if (me) { ch.setEnabled(false); ch.setAlpha(u.role == r ? 1f : .45f); }
                LinearLayout.LayoutParams p = Ui.wrap(); p.rightMargin = Ui.dp(app, 8);
                row.addView(ch, p);
            }
            c.addView(row);
        }

        LinearLayout list = Ui.col(app);
        list.setBackground(Ui.round(Ui.BG, 18, app));
        list.setClipToOutline(true);
        if (!me) {
            LinearLayout r1 = Ui.listRow(app, Ui.iconTile(app, "key", Ui.BLUE, Ui.SURFACE, 32, 10), "Сбросить пароль", null, null, true, v -> { ref[0].dismiss(); resetPassword(u); });
            r1.setBackground(Ui.pressable(Ui.BG, 0, app));
            list.addView(r1);
            list.addView(Ui.divider(app, 56));
        }
        LinearLayout r2 = Ui.listRow(app, Ui.iconTile(app, "devices", Ui.BLUE, Ui.SURFACE, 32, 10), "Выйти на всех устройствах",
                null, null, true,
                v -> { ref[0].dismiss(); app.task("Завершаем сеансы…", () -> { repo().logoutAll(u); return null; },
                        x -> app.toast(u.shortName() + " выйдет на всех устройствах")); });
        r2.setBackground(Ui.pressable(Ui.BG, 0, app));
        list.addView(r2);
        c.addView(Ui.margins(list, app, 20, 12, 20, 12));

        if (!me) {
            LinearLayout acts = Ui.col(app);
            acts.setPadding(Ui.dp(app, 20), 0, Ui.dp(app, 20), 0);
            acts.addView(Ui.button(app, u.active ? "Закрыть доступ" : "Открыть доступ", u.active ? "block" : "lock_open",
                    u.active ? Ui.Kind.DANGER : Ui.Kind.OK, v -> {
                        ref[0].dismiss();
                        boolean open = !u.active;
                        app.task(open ? "Открываем доступ…" : "Закрываем доступ…", () -> { repo().setActive(u, open); return null; }, x -> {
                            app.render();
                            app.toast("Доступ для " + u.shortName() + (open ? " открыт" : " закрыт"));
                        });
                    }), Ui.matchW());
            TextView del = Ui.button(app, "Удалить учётную запись (уволен)", null, Ui.Kind.TEXT, v -> {
                ref[0].dismiss();
                Ui.dialog(app, "Удалить учётную запись?", u.name + " больше не сможет войти.",
                        null, "Отмена", "Удалить", Ui.Kind.DANGER, () -> {
                            app.task("Удаляем…", () -> { repo().deleteUser(u); return null; }, x -> {
                                app.render();
                                app.toast("Учётная запись " + u.shortName() + " удалена");
                            });
                            return true;
                        });
            });
            del.setTextColor(Ui.RED);
            acts.addView(Ui.margins(del, app, 0, 8, 0, 0));
            c.addView(acts);
        }
        ref[0] = Ui.sheet(app, c);
    }

    private void resetPassword(User u) {
        Ui.dialog(app, "Сбросить пароль?", u.shortName() + " получит временный пароль.",
                null, "Отмена", "Сбросить", Ui.Kind.PRIMARY, () -> {
                    app.task("Сбрасываем пароль…", () -> repo().resetPassword(u), pwd -> showPassword(u, pwd));
                    return true;
                });
    }

    private void showPassword(User u, String pwd) {
        TextView box = Ui.text(app, pwd, 26, Ui.TEXT, true);
        box.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        box.setLetterSpacing(.12f);
        box.setGravity(Gravity.CENTER);
        box.setTextIsSelectable(true);
        box.setPadding(0, Ui.dp(app, 18), 0, Ui.dp(app, 18));
        box.setBackground(Ui.round(Ui.BG, 16, app));
        Ui.dialog(app, "Временный пароль", u.shortName(),
                box, "Готово", "Копировать", Ui.Kind.PRIMARY, () -> {
                    ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
                    ClipData clip = ClipData.newPlainText("Пароль", pwd);
                    if (Build.VERSION.SDK_INT >= 33) {
                        PersistableBundle extras = new PersistableBundle();
                        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                        clip.getDescription().setExtras(extras);
                    }
                    cm.setPrimaryClip(clip);
                    app.toast("Пароль скопирован");
                    return true;
                });
    }

    private void addUser() {
        LinearLayout box = Ui.col(app);
        Ui.Field name = new Ui.Field(app, "ФИО *", "", "Например: Орлова Анна", null, Ui.Field.plain());
        Ui.Field login = new Ui.Field(app, "Логин *", "", "orlova", null,
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        String[] roles = new String[Role.values().length];
        for (int i = 0; i < roles.length; i++) roles[i] = Role.values()[i].title;
        Ui.Picker role = new Ui.Picker(app, "Роль", roles, Role.SELLER.ordinal(), null);
        box.addView(name.view, Ui.matchW());
        box.addView(Ui.margins(login.view, app, 0, 14, 0, 0));
        box.addView(Ui.margins(role.view, app, 0, 14, 0, 0));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        d[0] = Ui.dialog(app, "Новый сотрудник", null, box, "Отмена", "Создать", Ui.Kind.PRIMARY, () -> {
            name.error(null); login.error(null);
            String newLogin = login.value().toLowerCase();
            if (name.value().split("\\s+").length < 2) { name.error("Укажите фамилию и имя"); return false; }
            if (!newLogin.matches("[a-z0-9_.]{3,30}")) { login.error("Латиница, цифры, точка или _, от 3 символов"); return false; }
            app.task("Создаём…", () -> repo().addUser(name.value(), newLogin, Role.values()[role.index]), err -> {
                if (err != null) { if (err.toLowerCase().contains("фамил") || err.startsWith("Укажите")) name.error(err); else login.error(err); return; }
                d[0].dismiss();
                app.render();
                User created = null;
                for (User x : repo().users()) if (x.login.equals(newLogin)) created = x;
                String temp = app.repo.takeTempPassword();
                if (created != null && temp != null) showPassword(created, temp); else app.toast("Сотрудник создан");
            });
            return false;
        });
    }
}
