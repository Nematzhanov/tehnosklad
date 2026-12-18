package ru.tehnosklad.server.catalog;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Positive;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Фотографии моделей. Смотреть может любой вошедший сотрудник, менять — менеджер и администратор.
 * Загруженный файл не сохраняется как есть: сервер проверяет, что это изображение разумного размера,
 * уменьшает его и пересжимает в JPEG. Так в базу не попадут метаданные (геолокация и т. п.),
 * «картинки-бомбы» и файлы, которые только притворяются изображением.
 */
@RestController
@RequestMapping("/api/products/{id}/photo")
@Validated
public class PhotoController {
    private static final int MAX_UPLOAD = 3 * 1024 * 1024;  // 3 МБ на входе
    private static final int MAX_SOURCE_SIDE = 4096;        // больше — отказ ещё до декодирования
    private static final long MAX_SOURCE_PIXELS = 16_000_000L; // не более 16 Мп (~64 МБ в памяти)
    private static final int MAX_SIDE = 1280;               // столько хранится в базе

    private final JdbcClient db;
    private final Audit audit;

    public PhotoController(JdbcClient db, Audit audit) { this.db = db; this.audit = audit; }

    private record Photo(byte[] content, String version) {}

    @GetMapping
    public ResponseEntity<byte[]> get(@PathVariable @Positive int id, @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        Photo p = db.sql("SELECT content, version FROM model_photos WHERE model_id = :id").param("id", id)
                .query((rs, i) -> new Photo(rs.getBytes(1), rs.getString(2))).optional()
                .orElseThrow(() -> ApiException.notFound("У товара нет фотографии"));
        String etag = "\"" + p.version() + "\"";
        CacheControl cache = CacheControl.maxAge(30, TimeUnit.DAYS).cachePrivate();
        if (etag.equals(ifNoneMatch)) return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cache).build();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).eTag(etag).cacheControl(cache).body(p.content());
    }

    @PutMapping(consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE})
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Transactional
    public Map<String, String> put(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me, HttpServletRequest req) throws IOException {
        if (req.getContentLengthLong() > MAX_UPLOAD) throw tooBig();
        String article = db.sql("SELECT article FROM models WHERE id = :id").param("id", id).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Товар не найден"));

        BufferedImage src = decode(readLimited(req.getInputStream()));
        BufferedImage img = shrink(src);
        byte[] jpeg = toJpeg(img);
        String version = HexFormat.of().formatHex(sha256(jpeg)).substring(0, 16);

        db.sql("""
                INSERT INTO model_photos(model_id, content, width, height, version, updated_by)
                VALUES (:id, :c, :w, :h, :v, :u)
                ON CONFLICT (model_id) DO UPDATE SET content = EXCLUDED.content, width = EXCLUDED.width, height = EXCLUDED.height,
                    version = EXCLUDED.version, updated_by = EXCLUDED.updated_by""")   // updated_at ставит триггер touch_model_photos
                .param("id", id).param("c", jpeg).param("w", img.getWidth()).param("h", img.getHeight())
                .param("v", version).param("u", me.id()).update();
        audit.log(me.id(), "PHOTO_SET", article + " · " + jpeg.length / 1024 + " КБ");
        return Map.of("photo", version);
    }

    @DeleteMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Transactional
    public Map<String, String> delete(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        int n = db.sql("DELETE FROM model_photos WHERE model_id = :id").param("id", id).update();
        if (n == 0) throw ApiException.notFound("У товара нет фотографии");
        audit.log(me.id(), "PHOTO_DELETE", String.valueOf(id));
        return Map.of("status", "ok");
    }

    // ---------------------------------------------------------------- обработка изображения
    private static byte[] readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            if (n == 0) continue;
            out.write(buf, 0, n);
            if (out.size() > MAX_UPLOAD) throw tooBig();
        }
        if (out.size() < 100) throw notImage();
        return out.toByteArray();
    }

    /** Размеры читаются из заголовка до декодирования, чтобы огромная картинка не заняла всю память. */
    private static BufferedImage decode(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) throw notImage();
            ImageReader r = readers.next();
            try {
                String fmt = r.getFormatName().toLowerCase();
                if (!fmt.equals("jpeg") && !fmt.equals("png")) throw notImage();
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if (w < 64 || h < 64) throw ApiException.badRequest("PHOTO_TOO_SMALL", "Фото слишком маленькое (минимум 64×64)");
                if (w > MAX_SOURCE_SIDE || h > MAX_SOURCE_SIDE || (long) w * h > MAX_SOURCE_PIXELS)
                    throw ApiException.badRequest("PHOTO_TOO_LARGE", "Слишком большое разрешение фото");
                BufferedImage img = r.read(0);
                if (img == null) throw notImage();
                return img;
            } finally {
                r.dispose();
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw notImage();
        }
    }

    /** Уменьшение до MAX_SIDE по большей стороне и перенос на белый фон (у PNG может быть прозрачность). */
    private static BufferedImage shrink(BufferedImage src) {
        double k = Math.min(1.0, (double) MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] toJpeg(BufferedImage img) throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.85f);
            w.setOutput(out);
            w.write(null, new IIOImage(img, null, null), p);
        } finally {
            w.dispose();
        }
        return bytes.toByteArray();
    }

    private static byte[] sha256(byte[] data) {
        try { return MessageDigest.getInstance("SHA-256").digest(data); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static ApiException notImage() { return ApiException.badRequest("NOT_IMAGE", "Файл не является фотографией JPEG или PNG"); }

    private static ApiException tooBig() { return ApiException.badRequest("PHOTO_TOO_BIG", "Фото больше 3 МБ"); }
}
