package ru.tehnosklad.server.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;
import ru.tehnosklad.server.security.Tokens;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final Audit audit;
    private final int sessionHours, maxAttempts, lockMinutes;
    // хеш для сравнения, когда логина нет: время ответа одинаковое, перебором логины не узнать
    private final String dummyHash;

    public AuthController(JdbcClient db, PasswordEncoder encoder, Audit audit,
                          @Value("${app.session-hours}") int sessionHours,
                          @Value("${app.login.max-attempts}") int maxAttempts,
                          @Value("${app.login.lock-minutes}") int lockMinutes) {
        this.db = db; this.encoder = encoder; this.audit = audit;
        this.sessionHours = sessionHours; this.maxAttempts = maxAttempts; this.lockMinutes = lockMinutes;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public record LoginRequest(
            @NotBlank(message = "Введите логин") @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_.]{3,30}$", message = "Неверный формат логина") String login,
            @NotBlank(message = "Введите пароль") @Size(max = 72, message = "Слишком длинный пароль") String password) {}

    public record UserInfo(int id, String login, String fullName, String role, boolean mustChangePassword) {}
    public record LoginResponse(String token, Instant expiresAt, UserInfo user) {}

    private record Row(int id, String login, String fullName, String hash, String role, boolean active,
                       boolean mustChange, int failed, Timestamp lockedUntil) {}

    @GetMapping("/health")
    public Map<String, String> health() { return Map.of("status", "ok"); }

    // без @Transactional: счётчик неудачных попыток должен сохраниться, даже когда ответ — ошибка
    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest r, HttpServletRequest req) {
        if (r.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw ApiException.badRequest("VALIDATION", "Слишком длинный пароль");
        String login = r.login().toLowerCase();
        Row u = db.sql("""
                SELECT id, login, full_name, password_hash, role, active, must_change_password, failed_attempts, locked_until
                FROM app_users WHERE login = :l""").param("l", login)
                .query((rs, i) -> new Row(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getBoolean(6), rs.getBoolean(7), rs.getInt(8), rs.getTimestamp(9)))
                .optional().orElse(null);
        if (u == null) {
            encoder.matches(r.password(), dummyHash);
            throw ApiException.unauthorized("BAD_CREDENTIALS", "Неверный логин или пароль");
        }
        boolean locked = u.lockedUntil() != null && u.lockedUntil().toInstant().isAfter(Instant.now());
        boolean ok = encoder.matches(r.password(), u.hash());
        // при блокировке ответ не зависит от пароля, иначе перебор продолжается и во время блокировки
        if (locked) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LOCKED", "Слишком много попыток. Вход временно заблокирован");
        if (!ok) {
            // атомарный инкремент в БД: параллельные запросы не обойдут лимит попыток
            db.sql("""
                    UPDATE app_users
                    SET failed_attempts = CASE WHEN failed_attempts + 1 >= :max THEN 0 ELSE failed_attempts + 1 END,
                        locked_until = CASE WHEN failed_attempts + 1 >= :max THEN :lu ELSE NULL END
                    WHERE id = :id""")
                    .param("max", maxAttempts)
                    .param("lu", Timestamp.from(Instant.now().plus(lockMinutes, ChronoUnit.MINUTES)))
                    .param("id", u.id()).update();
            audit.log(u.id(), "LOGIN_FAILED", null);
            throw ApiException.unauthorized("BAD_CREDENTIALS", "Неверный логин или пароль");
        }
        if (!u.active()) {
            audit.log(u.id(), "LOGIN_BLOCKED", null);
            throw ApiException.forbidden("Доступ закрыт. Обратитесь к администратору");
        }
        String token = Tokens.newToken();
        Instant exp = Instant.now().plus(sessionHours, ChronoUnit.HOURS);
        db.sql("INSERT INTO sessions(token_hash, user_id, expires_at, client_ip) VALUES (:h, :u, :e, :ip)")
                .param("h", Tokens.sha256(token)).param("u", u.id()).param("e", Timestamp.from(exp))
                .param("ip", req.getRemoteAddr()).update();
        db.sql("UPDATE app_users SET failed_attempts = 0, locked_until = NULL, last_seen = now() WHERE id = :id").param("id", u.id()).update();
        db.sql("DELETE FROM sessions WHERE expires_at < now()").update();
        audit.log(u.id(), "LOGIN", null);
        return new LoginResponse(token, exp, new UserInfo(u.id(), u.login(), u.fullName(), u.role(), u.mustChange()));
    }

    @PostMapping("/auth/logout")
    public Map<String, String> logout(@AuthenticationPrincipal CurrentUser me) {
        db.sql("DELETE FROM sessions WHERE token_hash = :h").param("h", me.tokenHash()).update();
        audit.log(me.id(), "LOGOUT", null);
        return Map.of("status", "ok");
    }

    @GetMapping("/auth/me")
    public UserInfo me(@AuthenticationPrincipal CurrentUser me) {
        db.sql("UPDATE app_users SET last_seen = now() WHERE id = :id").param("id", me.id()).update();
        return db.sql("SELECT id, login, full_name, role, must_change_password FROM app_users WHERE id = :id").param("id", me.id())
                .query((rs, i) -> new UserInfo(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBoolean(5))).single();
    }

    public record ChangePassword(@NotBlank @Size(max = 72) String oldPassword,
                                 @NotBlank @Size(min = 8, max = 72, message = "Пароль от 8 до 72 символов")
                                 @Pattern(regexp = "^(?=.*[A-Za-zА-Яа-яЁё])(?=.*\\d).+$", message = "Нужны буквы и цифры") String newPassword) {}

    @PostMapping("/auth/password")
    @Transactional
    public Map<String, String> changePassword(@AuthenticationPrincipal CurrentUser me, @Valid @RequestBody ChangePassword r) {
        if (r.oldPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || r.newPassword().getBytes(StandardCharsets.UTF_8).length > 72)
            throw ApiException.badRequest("VALIDATION", "Пароль не должен превышать 72 байта");
        String hash = db.sql("SELECT password_hash FROM app_users WHERE id = :id").param("id", me.id()).query(String.class).single();
        if (!encoder.matches(r.oldPassword(), hash)) throw ApiException.badRequest("BAD_PASSWORD", "Текущий пароль указан неверно");
        if (encoder.matches(r.newPassword(), hash)) throw ApiException.badRequest("SAME_PASSWORD", "Новый пароль должен отличаться от текущего");
        db.sql("UPDATE app_users SET password_hash = :h, must_change_password = FALSE WHERE id = :id")
                .param("h", encoder.encode(r.newPassword())).param("id", me.id()).update();
        // остальные сеансы пользователя завершаются
        db.sql("DELETE FROM sessions WHERE user_id = :id AND token_hash <> :t").param("id", me.id()).param("t", me.tokenHash()).update();
        audit.log(me.id(), "PASSWORD_CHANGED", null);
        return Map.of("status", "ok");
    }
}
