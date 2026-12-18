package ru.tehnosklad.server.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ограничение частоты запросов с одного IP: 240 запросов в минуту на весь API
 * и 10 попыток входа в минуту. Защищает от перебора паролей и от «заваливания» сервера.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private record Window(long minute, AtomicInteger count) {}
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    private boolean allow(String key, int limit) {
        long m = System.currentTimeMillis() / 60_000;
        if (windows.size() > 10_000) windows.entrySet().removeIf(e -> e.getValue().minute() != m);
        Window w = windows.compute(key, (k, old) -> old == null || old.minute() != m ? new Window(m, new AtomicInteger()) : old);
        return w.count().incrementAndGet() <= limit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String ip = req.getRemoteAddr();
        String uri = req.getRequestURI();
        boolean login = uri.startsWith("/api/auth/login");
        boolean pwd = uri.startsWith("/api/auth/password");
        if (!allow("all:" + ip, 240) || (login && !allow("login:" + ip, 10)) || (pwd && !allow("pwd:" + ip, 10))) {
            res.setHeader("Retry-After", "60");
            JsonErrors.write(res, 429, "TOO_MANY_REQUESTS", "Слишком много запросов. Повторите через минуту");
            return;
        }
        chain.doFilter(req, res);
    }
}
