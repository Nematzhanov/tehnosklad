package ru.tehnosklad;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import ru.tehnosklad.data.ApiRepository;
import ru.tehnosklad.data.Model.User;
import ru.tehnosklad.data.PhotoCache;
import ru.tehnosklad.data.ServerFinder;
import ru.tehnosklad.screens.HomeScreen;
import ru.tehnosklad.screens.LoginScreen;
import ru.tehnosklad.screens.PasswordDialog;
import ru.tehnosklad.screens.ProductsScreen;
import ru.tehnosklad.screens.ReportsScreen;
import ru.tehnosklad.screens.Screen;
import ru.tehnosklad.ui.Ui;

/**
 * Одна активность: стек экранов, плавающая панель навигации, всплывающие уведомления
 * и фоновые задачи — сеть никогда не блокирует экран, пока идёт запрос, показывается индикатор.
 */
public class MainActivity extends AppCompatActivity {
    public ApiRepository repo;
    public PhotoCache photos;
    public User user;

    /** Состояние поиска сервера в локальной сети — его показывает экран входа. */
    public enum Server { SEARCHING, FOUND, NOT_FOUND }
    public Server serverState = Server.SEARCHING;
    public String serverError;

    private final Deque<Screen> stack = new ArrayDeque<>();
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private FrameLayout content, busy;
    private TextView busyText;
    private LinearLayout nav;
    private TextView snack;
    private int insetBottom, busyCount;
    private long lastRefresh;

    private ActivityResultLauncher<PickVisualMediaRequest> galleryLauncher;
    private ActivityResultLauncher<Uri> cameraLauncher;
    private Consumer<Uri> photoCallback;
    private Uri cameraUri;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        // поворот экрана или смена размера шрифта пересоздают активность — сеанс и открытый экран сохраняются
        Object[] kept = (Object[]) getLastCustomNonConfigurationInstance();
        repo = kept != null ? (ApiRepository) kept[0] : new ApiRepository(this, null);
        photos = new PhotoCache(this, repo);

        galleryLauncher = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> deliverPhoto(uri));
        cameraLauncher = registerForActivityResult(new ActivityResultContracts.TakePicture(), ok -> deliverPhoto(ok ? cameraUri : null));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        nav = buildNav();
        root.addView(nav, Ui.frame(-1, Ui.dp(this, 64), Gravity.BOTTOM));

        snack = Ui.semi(this, "", 14, Color.WHITE);
        snack.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 14));
        snack.setBackground(Ui.round(0xF0111318, 999, this));
        snack.setGravity(Gravity.CENTER);
        snack.setVisibility(View.GONE);
        root.addView(snack, Ui.frame(-1, -2, Gravity.BOTTOM));

        busy = buildBusy();
        root.addView(busy, new FrameLayout.LayoutParams(-1, -1));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            Insets s = ins.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            content.setPadding(s.left, s.top, s.right, 0);
            insetBottom = s.bottom;
            placeFloating();
            return WindowInsetsCompat.CONSUMED;
        });
        setContentView(root);
        // одинаково на всех версиях Android: приложение рисует под системными панелями и само отступает от них
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        androidx.core.view.WindowInsetsControllerCompat bars = new androidx.core.view.WindowInsetsControllerCompat(getWindow(), root);
        bars.setAppearanceLightStatusBars(true);
        bars.setAppearanceLightNavigationBars(true);
        placeFloating(); // отступы панели навигации — сразу, даже если система не пришлёт размеры своих панелей
        ViewCompat.requestApplyInsets(root);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (busyCount > 0) return; // пока идёт запрос, экран не меняем
                if (stack.size() > 1) { stack.pop(); render(); }
                // с вкладок «Товары» и «Отчёты» «назад» ведёт на главную, а не закрывает приложение
                else if (user != null && !(stack.peek() instanceof HomeScreen)) openTab(0);
                else finish();
            }
        });
        if (kept != null && kept[1] != null) {
            user = (User) kept[1];
            serverState = Server.FOUND;
            @SuppressWarnings("unchecked") Deque<Screen> screens = (Deque<Screen>) kept[2];
            for (Screen s : screens) s.app = this;
            stack.addAll(screens);
            render();
            if (user.mustChangePassword) PasswordDialog.show(this, true);
            return;
        }
        reset(new LoginScreen());
        findServer();
    }

    @SuppressWarnings("deprecation")
    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        return new Object[]{repo, user, new ArrayDeque<>(stack)};
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (user != null) refreshQuietly(); // вернулись в приложение — данные могли измениться
    }

    private void placeFloating() {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) nav.getLayoutParams();
        p.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 12));
        nav.setLayoutParams(p);
        FrameLayout.LayoutParams s = (FrameLayout.LayoutParams) snack.getLayoutParams();
        s.setMargins(Ui.dp(this, 24), 0, Ui.dp(this, 24), insetBottom + Ui.dp(this, 88));
        snack.setLayoutParams(s);
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(), insetBottom);
    }

    // ---------------------------------------------------------------- фоновые задачи
    public interface Work<T> { T run() throws Exception; }

    /** Выполнить работу в фоне. busyText != null — экран блокируется и показывает индикатор с этим текстом. */
    public <T> void task(String busyText, Work<T> w, Consumer<T> ok) { task(busyText, w, ok, null); }

    public <T> void task(String busyText, Work<T> w, Consumer<T> ok, Consumer<String> fail) {
        if (busyText != null) showBusy(busyText);
        work.execute(() -> {
            T r = null;
            Throwable err = null;
            try { r = w.run(); } catch (Throwable t) { err = t; }
            T fr = r;
            Throwable fe = err;
            main.post(() -> {
                if (busyText != null) hideBusy();
                if (isFinishing() || isDestroyed()) return;
                if (fe == null) { if (ok != null) ok.accept(fr); return; }
                if (fe instanceof ApiRepository.ApiError a && a.sessionLost() && user != null) { sessionLost(a.getMessage()); return; }
                String msg = fe instanceof IllegalArgumentException && fe.getMessage() != null ? fe.getMessage()
                        : "Что-то пошло не так. Попробуйте ещё раз";
                if (fail != null) fail.accept(msg); else toast(msg);
            });
        });
    }

    private FrameLayout buildBusy() {
        FrameLayout f = new FrameLayout(this);
        f.setClickable(true);   // перехватывает нажатия, пока идёт запрос
        f.setFocusable(true);
        f.setVisibility(View.GONE);
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16));
        card.setBackground(Ui.round(Ui.SURFACE, 20, this));
        card.setElevation(Ui.dp(this, 12));
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        card.addView(pb, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
        busyText = Ui.semi(this, "", 15, Ui.TEXT);
        card.addView(Ui.margins(busyText, this, 14, 0, 0, 0));
        f.addView(card, Ui.frame(-2, -2, Gravity.CENTER));
        return f;
    }

    private final Runnable revealBusy = () -> {
        busy.setBackgroundColor(0x33000000);
        busy.getChildAt(0).setVisibility(View.VISIBLE);
    };

    private void showBusy(String text) {
        busyText.setText(text);
        if (busyCount++ > 0) return;
        busy.setBackgroundColor(Color.TRANSPARENT);
        busy.getChildAt(0).setVisibility(View.INVISIBLE);
        busy.setVisibility(View.VISIBLE);
        main.postDelayed(revealBusy, 300); // быстрые запросы проходят без мигания индикатора
    }

    private void hideBusy() {
        if (--busyCount > 0) return;
        busyCount = 0;
        main.removeCallbacks(revealBusy);
        busy.setVisibility(View.GONE);
    }

    // ---------------------------------------------------------------- сервер и данные
    public String manualServer() { return prefs.getString("manual_server", null); }

    /** Найти сервер в локальной сети (или проверить адрес, указанный вручную). */
    public void findServer() {
        serverState = Server.SEARCHING;
        serverError = null;
        renderIfLogin();
        String manual = manualServer(), last = prefs.getString("last_server", null);
        task(null, () -> ServerFinder.find(this, manual, last, 7000), url -> {
            repo.setBase(url);
            prefs.edit().putString("last_server", url).apply();
            serverState = Server.FOUND;
            renderIfLogin();
        }, err -> {
            serverState = Server.NOT_FOUND;
            serverError = err;
            renderIfLogin();
        });
    }

    /** null — снова искать сервер автоматически. */
    public void setManualServer(String url) {
        if (url == null) prefs.edit().remove("manual_server").apply();
        else prefs.edit().putString("manual_server", url).apply();
        repo.setBase(null);
        findServer();
    }

    private void renderIfLogin() { if (stack.peek() instanceof LoginScreen) render(); }

    /** Тихо обновить данные с сервера (не чаще раза в 20 секунд) и перерисовать экран. */
    public void refreshQuietly() {
        if (user == null || user.mustChangePassword || System.currentTimeMillis() - lastRefresh < 20_000) return;
        lastRefresh = System.currentTimeMillis();
        task(null, () -> { repo.refresh(); photos.prune(repo.products()); return null; }, r -> { if (user != null) render(); }, err -> { });
    }

    public void signedIn(User u) {
        user = u;
        lastRefresh = System.currentTimeMillis();
        prefs.edit().putString("last_login", u.login).apply();
        reset(new HomeScreen());
    }

    public String lastLogin() { return prefs.getString("last_login", ""); }

    public void logout() {
        task("Выход…", () -> { repo.logout(); return null; }, r -> { user = null; reset(new LoginScreen()); });
    }

    private void sessionLost(String msg) {
        user = null;
        repo.logout();
        reset(new LoginScreen());
        toast(msg);
    }

    // ---------------------------------------------------------------- фото с камеры и из галереи
    public void pickPhoto(Consumer<Uri> cb) {
        photoCallback = cb;
        galleryLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
    }

    public void takePhoto(Consumer<Uri> cb) {
        try {
            File dir = new File(getCacheDir(), "camera");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "shot.jpg");
            cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            photoCallback = cb;
            cameraLauncher.launch(cameraUri);
        } catch (Exception e) {
            toast("Камера недоступна");
        }
    }

    public void clearCameraTemp() {
        File f = new File(new File(getCacheDir(), "camera"), "shot.jpg");
        if (f.exists()) f.delete();
    }

    private void deliverPhoto(Uri uri) {
        Consumer<Uri> cb = photoCallback;
        photoCallback = null;
        if (uri != null && cb != null) cb.accept(uri);
    }

    // ---------------------------------------------------------------- навигация
    private static final String[][] TABS = {{"home", "Главная"}, {"inventory_2", "Товары"}, {"bar_chart", "Отчёты"}};

    private LinearLayout buildNav() {
        LinearLayout n = Ui.row(this);
        n.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        n.setBackground(Ui.round(0xF5FFFFFF, 999, this));
        n.setElevation(Ui.dp(this, 10));
        return n;
    }

    private void renderNav(String active) {
        nav.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            boolean on = TABS[i][1].equals(active);
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            item.setBackground(Ui.pressable(on ? Ui.BLUE_BG : Color.TRANSPARENT, 999, this));
            item.addView(Ui.icon(this, TABS[i][0], 22, on ? Ui.BLUE : Ui.SUBTLE));
            TextView l = Ui.semi(this, TABS[i][1], 11, on ? Ui.BLUE_DARK : Ui.SUBTLE);  // подпись мелкая: тёмный синий даёт контраст 5,6:1
            l.setGravity(Gravity.CENTER);
            item.addView(Ui.margins(l, this, 0, 2, 0, 0));
            item.setContentDescription(TABS[i][1]);
            item.setSelected(on);
            item.setOnClickListener(v -> openTab(idx));
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
    }

    public void openTab(int i) {
        reset(i == 0 ? new HomeScreen() : i == 1 ? new ProductsScreen(null, false) : new ReportsScreen(ReportsScreen.SALES, false));
        refreshQuietly();
    }

    public void push(Screen s) { s.app = this; stack.push(s); render(); }

    public void reset(Screen s) { stack.clear(); push(s); }

    public void back() { if (stack.size() > 1) { stack.pop(); render(); } }

    /** Перерисовать текущий экран после изменения данных. */
    public void render() {
        Screen top = stack.peek();
        if (top == null) return;
        content.removeAllViews();
        content.addView(top.build(), new FrameLayout.LayoutParams(-1, -1));
        String tab = top.tab();
        nav.setVisibility(tab == null ? View.GONE : View.VISIBLE);
        if (tab != null) renderNav(tab);
    }

    public void toast(String msg) {
        snack.setText(msg);
        snack.setVisibility(View.VISIBLE);
        snack.setAlpha(0f);
        snack.setTranslationY(Ui.dp(this, 12));
        snack.animate().alpha(1f).translationY(0).setDuration(220).start();
        snack.removeCallbacks(hideSnack);
        snack.postDelayed(hideSnack, msg.length() > 60 ? 4500 : 2800);
    }

    private final Runnable hideSnack = () -> snack.animate().alpha(0f).setDuration(160)
            .withEndAction(() -> snack.setVisibility(View.GONE)).start();

    public boolean isAdmin() { return user != null && user.isAdmin(); }
}
