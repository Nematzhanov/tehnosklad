package ru.tehnosklad.server.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Проверяет заголовок Authorization: Bearer &lt;токен&gt;. Токен ищется в БД по SHA-256;
 * сеанс должен быть не просрочен, а пользователь — активен. Иначе запрос идёт дальше без
 * аутентификации, и защищённые адреса вернут 401.
 */
public class TokenAuthFilter extends OncePerRequestFilter {
    private final JdbcClient db;

    public TokenAuthFilter(JdbcClient db) { this.db = db; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String h = req.getHeader("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
            String token = h.substring(7).trim();
            if (Tokens.wellFormed(token)) {
                String hash = Tokens.sha256(token);
                Optional<CurrentUser> u = db.sql("""
                        SELECT u.id, u.login, u.full_name, u.role, u.must_change_password FROM sessions s JOIN app_users u ON u.id = s.user_id
                        WHERE s.token_hash = :h AND s.expires_at > now() AND u.active
                        """).param("h", hash)
                        .query((rs, i) -> new CurrentUser(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), hash, rs.getBoolean(5)))
                        .optional();
                if (u.isPresent()) {
                    CurrentUser cu = u.get();
                    if (cu.mustChangePassword() && !allowedWithTempPassword(req)) {
                        JsonErrors.write(res, 403, "PASSWORD_CHANGE_REQUIRED", "Сначала смените временный пароль");
                        return;
                    }
                    var auth = new UsernamePasswordAuthenticationToken(cu, null, List.of(new SimpleGrantedAuthority("ROLE_" + cu.role())));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }
        }
        chain.doFilter(req, res);
    }

    /** При временном пароле разрешены только его смена, выход и проверка текущего профиля. */
    private static boolean allowedWithTempPassword(HttpServletRequest req) {
        String p = req.getRequestURI();
        return "/api/auth/password".equals(p) || "/api/auth/logout".equals(p)
                || "/api/auth/me".equals(p) || "/api/auth/login".equals(p) || "/api/health".equals(p);
    }
}
