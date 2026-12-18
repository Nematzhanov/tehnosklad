package ru.tehnosklad.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.tehnosklad.data.Model.Product;

/**
 * Фотографии моделей: сервер (база данных) → память телефона → экран.
 * Файл скачивается один раз и хранится во внутренней памяти приложения (files/photos/{id}_{версия}.jpg) —
 * при следующем запуске фото показывается сразу и без сети. Новая версия на сервере (её номер приходит
 * вместе со списком товаров) скачивается заново, старая удаляется. Уменьшенные копии держатся в памяти.
 */
public final class PhotoCache {
    private final Context ctx;
    private final ApiRepository api;
    private final File dir;
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> loading = new HashSet<>();
    private final LruCache<String, Bitmap> memory;

    public PhotoCache(Context c, ApiRepository api) {
        this.ctx = c.getApplicationContext();
        this.api = api;
        this.dir = new File(ctx.getFilesDir(), "photos");
        if (!dir.exists()) dir.mkdirs();
        int kb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
        memory = new LruCache<String, Bitmap>(kb) {
            @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
        };
    }

    private static boolean validVersion(String v) { return v != null && v.matches("[0-9a-f]{16}"); }

    private File file(Product p) { return new File(dir, p.id + "_" + p.photo + ".jpg"); }

    /**
     * Показать фото товара в ImageView. sizePx — сторона, под которую уменьшить картинку.
     * onShown вызывается, когда фото появилось (чтобы скрыть заглушку).
     */
    public void show(Product p, ImageView v, int sizePx, Runnable onShown) {
        if (!validVersion(p.photo)) return;
        String key = p.id + "_" + p.photo + "@" + sizePx;
        v.setTag(key);
        Bitmap hit = memory.get(key);
        if (hit != null) { v.setImageBitmap(hit); if (onShown != null) onShown.run(); return; }
        io.execute(() -> {
            Bitmap b = null;
            try {
                File f = file(p);
                if (!f.exists()) download(p, f);
                if (f.exists()) b = decode(f, sizePx);
            } catch (Exception ignore) {
                // нет сети — останется заглушка; в следующий раз фото попробуем скачать снова
            }
            if (b == null) return;
            memory.put(key, b);
            Bitmap fb = b;
            main.post(() -> {
                if (!key.equals(v.getTag())) return; // View уже показывает другой товар
                v.setAlpha(0f);
                v.setImageBitmap(fb);
                v.animate().alpha(1f).setDuration(180).start();
                if (onShown != null) onShown.run();
            });
        });
    }

    /** Один товар скачивается одним потоком, даже если его фото показано на экране дважды. */
    private void download(Product p, File f) throws java.io.IOException {
        String k = p.id + "_" + p.photo;
        synchronized (loading) {
            while (loading.contains(k)) { try { loading.wait(); } catch (InterruptedException e) { return; } }
            if (f.exists()) return;
            loading.add(k);
        }
        try {
            byte[] jpeg = api.downloadPhoto(p.id);
            if (jpeg == null) return;
            File tmp = new File(dir, k + ".tmp");
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(jpeg); }
            if (!tmp.renameTo(f)) tmp.delete();
            // прежние версии фото этой модели больше не нужны
            File[] old = dir.listFiles((d, n) -> n.startsWith(p.id + "_") && !n.equals(f.getName()));
            if (old != null) for (File x : old) x.delete();
        } finally {
            synchronized (loading) { loading.remove(k); loading.notifyAll(); }
        }
    }

    /** Удалить из памяти телефона фото, которых больше нет на сервере. Вызывать из фонового потока. */
    public void prune(List<Product> products) {
        Set<String> keep = new HashSet<>();
        for (Product p : products) if (validVersion(p.photo)) keep.add(file(p).getName());
        File[] all = dir.listFiles();
        if (all != null) for (File x : all) if (!keep.contains(x.getName())) x.delete();
    }

    private static Bitmap decode(File f, int sizePx) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0) { f.delete(); return null; } // испорченный файл — скачаем заново
        o.inSampleSize = sample(o.outWidth, o.outHeight, sizePx);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static int sample(int w, int h, int target) {
        int s = 1;
        while (Math.max(w, h) / (s * 2) >= target) s *= 2;
        return s;
    }

    // ---------------------------------------------------------------- подготовка к отправке
    /**
     * Фото с камеры или из галереи → JPEG до 1280 px по большей стороне, повёрнутый как в камере.
     * Уменьшаем на телефоне, чтобы не гнать по сети 10-мегабайтные снимки. Вызывать из фонового потока.
     */
    public static byte[] prepareUpload(Context c, Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        if (o.outWidth <= 0) throw new IllegalArgumentException("Не удалось открыть фото");
        if (Math.min(o.outWidth, o.outHeight) < 64) throw new IllegalArgumentException("Фото слишком маленькое");
        o.inSampleSize = sample(o.outWidth, o.outHeight, 1280);
        o.inJustDecodeBounds = false;
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new IllegalArgumentException("Не удалось открыть фото");

        int rotate = 0;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            int or = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            rotate = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignore) { }
        float k = Math.min(1f, 1280f / Math.max(b.getWidth(), b.getHeight()));
        if (rotate != 0 || k < 1f) {
            Matrix m = new Matrix();
            m.postScale(k, k);
            m.postRotate(rotate);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (r != b) b.recycle();
            b = r;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int q = 85; q >= 50; q -= 15) {
            out.reset();
            b.compress(Bitmap.CompressFormat.JPEG, q, out);
            if (out.size() < 2_800_000) break;
        }
        b.recycle();
        return out.toByteArray();
    }
}
