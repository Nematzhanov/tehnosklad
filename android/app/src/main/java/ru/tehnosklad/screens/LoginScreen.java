package ru.tehnosklad.screens;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import ru.tehnosklad.MainActivity;
import ru.tehnosklad.data.Model.User;
import ru.tehnosklad.data.ServerFinder;
import ru.tehnosklad.ui.Ui;

public class LoginScreen extends Screen {
    private String login, password = "", error, passwordError;
    private boolean signingIn; // клавиша Enter и кнопка не должны запускать второй вход, пока идёт первый

    @Override
    public View build() {
        if (login == null) login = app.lastLogin();
        LinearLayout b = Ui.col(app);
        b.setPadding(Ui.dp(app, 24), 0, Ui.dp(app, 24), 0);

        TextView logo = Ui.iconTile(app, "kitchen", Ui.BLUE, Ui.BLUE_BG, 64, 20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(app, 64), Ui.dp(app, 64));
        lp.setMargins(0, Ui.dp(app, 48), 0, Ui.dp(app, 24));
        b.addView(logo, lp);

        b.addView(Ui.text(app, "Вход в ТехноСклад", 30, Ui.TEXT, true));
        b.addView(Ui.margins(Ui.text(app, "Учёт бытовой техники на складе и в магазине", 16, Ui.MUTED, false), app, 0, 8, 0, 32));

        Ui.Field fl = new Ui.Field(app, "Логин", login, "Например, ivanov", null,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        Ui.Field fp = new Ui.Field(app, "Пароль", password, "Пароль", null, Ui.Field.password()).passwordToggle();
        fl.edit.setTypeface(android.graphics.Typeface.DEFAULT); // тип «без подсказок клавиатуры» иначе включает моноширинный шрифт
        if (passwordError != null) fp.error(passwordError);
        keep(fl.edit, true);
        keep(fp.edit, false);
        fl.edit.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        fp.edit.setId(View.generateViewId());
        fl.edit.setNextFocusForwardId(fp.edit.getId());
        fp.edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        b.addView(fl.view, Ui.matchW());
        b.addView(Ui.margins(fp.view, app, 0, 16, 0, 0));

        TextView forgot = Ui.button(app, "Забыли пароль?", null, Ui.Kind.TEXT, v ->
                Ui.dialog(app, "Восстановление пароля",
                        "Обратитесь к администратору — он выдаст временный пароль.",
                        null, null, "Понятно", Ui.Kind.PRIMARY, null));
        forgot.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        forgot.setPadding(0, 0, 0, 0);
        b.addView(Ui.margins(forgot, app, 0, 8, 0, 0));

        View grow = new View(app);
        b.addView(grow, new LinearLayout.LayoutParams(1, 0, 1));

        b.addView(Ui.margins(serverStatus(), app, 0, 16, 0, 0));
        if (error != null) {
            TextView e = Ui.text(app, error, 14, Ui.RED, false);
            e.setPadding(Ui.dp(app, 14), Ui.dp(app, 12), Ui.dp(app, 14), Ui.dp(app, 12));
            e.setBackground(Ui.round(Ui.RED_BG, 14, app));
            b.addView(Ui.margins(e, app, 0, 12, 0, 0));
        }

        // главное действие — внизу, в зоне большого пальца
        TextView go = Ui.button(app, "Войти", null, Ui.Kind.PRIMARY, v -> signIn(fl, fp));
        fp.edit.setOnEditorActionListener((v, id, e) -> { if (id == EditorInfo.IME_ACTION_DONE) { signIn(fl, fp); return true; } return false; });
        b.addView(Ui.margins(go, app, 0, 12, 0, 24));
        return page(b, false);
    }

    /** Введённое сохраняется при каждом изменении — экран перерисовывается, когда находится сервер. */
    private void keep(EditText e, boolean isLogin) {
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { if (isLogin) login = s.toString(); else password = s.toString(); }
        });
    }

    private void signIn(Ui.Field fl, Ui.Field fp) {
        String l = fl.value().toLowerCase(), p = fp.edit.getText().toString();
        fl.error(null); fp.error(null);
        if (l.isEmpty()) { fl.error("Введите логин"); return; }
        if (p.isEmpty()) { fp.error("Введите пароль"); return; }
        if (error != null || passwordError != null) { error = null; passwordError = null; app.render(); }
        if (signingIn) return;
        signingIn = true;
        hideKeyboard();
        MainActivity a = app;
        a.task("Вход…", () -> {
            if (a.repo.base() == null) a.repo.setBase(ServerFinder.find(a, a.manualServer(), null, 7000));
            return a.repo.login(l, p);
        }, (User u) -> {
            signingIn = false;
            password = "";
            a.serverState = MainActivity.Server.FOUND;
            a.signedIn(u);
            if (u.mustChangePassword) PasswordDialog.show(a, true);
            else a.toast("Здравствуйте, " + u.shortName());
        }, err -> {
            signingIn = false;
            // ошибка показывается в одном месте: либо под паролем, либо плашкой над кнопкой
            if (err.contains("логин или пароль")) { passwordError = err; error = null; }
            else { error = err; passwordError = null; }
            a.render();
        });
    }

    private void hideKeyboard() {
        View f = app.getCurrentFocus();
        if (f != null) ((android.view.inputmethod.InputMethodManager) app.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- сервер в локальной сети
    private View serverStatus() {
        LinearLayout r = Ui.row(app);
        r.setPadding(Ui.dp(app, 14), Ui.dp(app, 10), Ui.dp(app, 8), Ui.dp(app, 10));
        r.setMinimumHeight(Ui.dp(app, 52));
        r.setBackground(Ui.pressable(Ui.SURFACE, 16, app));
        String manual = app.manualServer();
        String title, sub;
        switch (app.serverState) {
            case SEARCHING -> {
                ProgressBar pb = new ProgressBar(app);
                pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
                r.addView(pb, new LinearLayout.LayoutParams(Ui.dp(app, 18), Ui.dp(app, 18)));
                title = "Ищем сервер в сети…";
                sub = manual == null ? null : ServerFinder.host(manual);
            }
            case FOUND -> {
                r.addView(dot(Ui.GREEN));
                title = "Сервер подключён";
                sub = ServerFinder.host(app.repo.base()) + (manual == null ? "" : " · указан вручную");
            }
            default -> {
                r.addView(dot(Ui.RED));
                title = "Сервер не найден";
                sub = app.serverError;
            }
        }
        LinearLayout t = Ui.col(app);
        t.addView(Ui.semi(app, title, 14, Ui.TEXT));
        if (sub != null) t.addView(Ui.margins(Ui.text(app, sub, 12, Ui.SUBTLE, false), app, 0, 2, 0, 0));
        LinearLayout.LayoutParams tl = Ui.weight(1);
        tl.leftMargin = Ui.dp(app, 12);
        r.addView(t, tl);
        if (app.serverState == MainActivity.Server.NOT_FOUND) {
            TextView retry = Ui.button(app, "Повторить", null, Ui.Kind.TEXT, v -> { error = null; app.findServer(); });
            r.addView(retry);
        } else {
            r.addView(Ui.icon(app, "chevron_right", 20, 0xFFC2C8D0));
        }
        r.setContentDescription(title);
        r.setOnClickListener(v -> serverDialog());
        return r;
    }

    private TextView dot(int color) {
        TextView d = new TextView(app);
        d.setBackground(Ui.round(color, 999, app));
        d.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(app, 10), Ui.dp(app, 10)));
        return d;
    }

    private void serverDialog() {
        LinearLayout box = Ui.col(app);
        String manual = app.manualServer();
        Ui.Field f = new Ui.Field(app, "Адрес сервера", manual == null ? "" : manual, "https://192.168.0.10:8443",
                "Пусто — искать автоматически", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(f.view, Ui.matchW());
        Ui.dialog(app, "Сервер", null, box, "Отмена", "Сохранить", Ui.Kind.PRIMARY, () -> {
                    String u = f.value();
                    while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
                    if (!u.isEmpty()) {
                        if (!u.startsWith("http")) u = "https://" + u;
                        try {
                            java.net.URL url = new java.net.URL(u);
                            if (!"https".equals(url.getProtocol()) || url.getHost().isEmpty()
                                    || !url.getPath().isEmpty() || url.getQuery() != null || url.getUserInfo() != null) {
                                f.error("Нужен адрес вида https://адрес:порт");
                                return false;
                            }
                        } catch (java.net.MalformedURLException e) {
                            f.error("Некорректный адрес");
                            return false;
                        }
                    }
                    error = null;
                    app.setManualServer(u.isEmpty() ? null : u);
                    return true;
                });
    }
}
