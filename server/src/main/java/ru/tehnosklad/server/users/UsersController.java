package ru.tehnosklad.server.users;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.common.Audit;
import ru.tehnosklad.server.error.ApiException;
import ru.tehnosklad.server.security.CurrentUser;
import ru.tehnosklad.server.security.Tokens;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Администрирование сотрудников. Весь контроллер доступен только роли ADMIN. */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class UsersController {
    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final Audit audit;

    public UsersController(JdbcClient db, PasswordEncoder encoder, Audit audit) { this.db = db; this.encoder = encoder; this.audit = audit; }

    public record User(int id, String fullName, String login, String role, boolean active, LocalDateTime lastSeen) {}
    public record NewUser(@NotBlank @Size(max = 100) @Pattern(regexp = "^[\\p{L}\\-]+(\\s+[\\p{L}\\-]+){1,2}$", message = "Укажите фамилию и имя") String fullName,
                          @NotBlank @Pattern(regexp = "^[a-z0-9_.]{3,30}$", message = "Латиница и цифры, от 3 символов") String login,
                          @NotBlank @Pattern(regexp = "^(ADMIN|MANAGER|KEEPER|HEAD|SELLER)$", message = "Неизвестная роль") String role) {}
    public record RoleInput(@NotBlank @Pattern(regexp = "^(ADMIN|MANAGER|KEEPER|HEAD|SELLER)$", message = "Неизвестная роль") String role) {}
    public record ActiveInput(@NotNull(message = "Укажите статус") Boolean active) {}
    public record TempPassword(String login, String temporaryPassword) {}

    private User find(int id) {
        return db.sql("SELECT id, full_name, login, role, active, last_seen::timestamp FROM app_users WHERE id = :id").param("id", id)
                .query((rs, i) -> new User(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBoolean(5),
                        rs.getObject(6, LocalDateTime.class))).optional()
                .orElseThrow(() -> ApiException.notFound("Пользователь не найден"));
    }

    /** Администратор не может изменить себя: так нельзя случайно оставить систему без администратора. */
    private User other(int id, CurrentUser me) {
        if (id == me.id()) throw ApiException.forbidden("Свою роль и доступ изменить нельзя — это делает другой администратор");
        return find(id);
    }

    @GetMapping
    public List<User> list() {
        return db.sql("SELECT id, full_name, login, role, active, last_seen::timestamp FROM app_users ORDER BY active DESC, full_name")
                .query((rs, i) -> new User(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBoolean(5),
                        rs.getObject(6, LocalDateTime.class))).list();
    }

    @PostMapping
    @Transactional
    public TempPassword create(@Valid @RequestBody NewUser in, @AuthenticationPrincipal CurrentUser me) {
        boolean taken = db.sql("SELECT count(*) FROM app_users WHERE login = :l").param("l", in.login()).query(Integer.class).single() > 0;
        if (taken) throw ApiException.conflict("LOGIN_TAKEN", "Логин уже занят");
        String pwd = Tokens.tempPassword();
        audit.context(me.id());   // USER_CREATE, USER_ROLE, USER_BLOCK/UNBLOCK, USER_DELETE пишет триггер audit_users
        db.sql("""
                INSERT INTO app_users(full_name, login, password_hash, role, must_change_password) VALUES (:n, :l, :h, :r, TRUE)""")
                .param("n", in.fullName().trim().replaceAll("\\s+", " ")).param("l", in.login()).param("h", encoder.encode(pwd))
                .param("r", in.role()).update();
        return new TempPassword(in.login(), pwd);
    }

    @PutMapping("/{id}/role")
    @Transactional
    public User role(@PathVariable @Positive int id, @Valid @RequestBody RoleInput in, @AuthenticationPrincipal CurrentUser me) {
        other(id, me);
        audit.context(me.id());
        db.sql("UPDATE app_users SET role = :r WHERE id = :id").param("r", in.role()).param("id", id).update();
        return find(id);
    }

    @PutMapping("/{id}/active")
    @Transactional
    public User active(@PathVariable @Positive int id, @Valid @RequestBody ActiveInput in, @AuthenticationPrincipal CurrentUser me) {
        other(id, me);
        audit.context(me.id());
        db.sql("UPDATE app_users SET active = :a WHERE id = :id").param("a", in.active()).param("id", id).update();
        if (!in.active()) db.sql("DELETE FROM sessions WHERE user_id = :id").param("id", id).update();
        return find(id);
    }

    @PostMapping("/{id}/reset-password")
    @Transactional
    public TempPassword reset(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        User u = other(id, me);
        String pwd = Tokens.tempPassword();
        db.sql("UPDATE app_users SET password_hash = :h, must_change_password = TRUE, failed_attempts = 0, locked_until = NULL WHERE id = :id")
                .param("h", encoder.encode(pwd)).param("id", id).update();
        db.sql("DELETE FROM sessions WHERE user_id = :id").param("id", id).update();
        audit.log(me.id(), "USER_RESET_PASSWORD", u.login());
        return new TempPassword(u.login(), pwd);
    }

    @PostMapping("/{id}/logout-all")
    public Map<String, Integer> logoutAll(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        find(id);
        int n = db.sql("DELETE FROM sessions WHERE user_id = :id AND token_hash <> :t").param("id", id).param("t", me.tokenHash()).update();
        audit.log(me.id(), "USER_LOGOUT_ALL", String.valueOf(id));
        return Map.of("closedSessions", n);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, String> delete(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        other(id, me);
        audit.context(me.id());
        db.sql("DELETE FROM app_users WHERE id = :id").param("id", id).update();
        return Map.of("status", "ok");
    }
}
