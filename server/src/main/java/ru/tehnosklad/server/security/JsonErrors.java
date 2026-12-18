package ru.tehnosklad.server.security;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

/** Ответ-ошибка из фильтров (до контроллеров), в том же формате, что и GlobalExceptionHandler. */
final class JsonErrors {
    private JsonErrors() {}

    static void write(HttpServletResponse r, int status, String code, String message) throws IOException {
        r.setStatus(status);
        r.setContentType("application/json;charset=UTF-8");
        r.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message.replace("\"", "'")
                + "\",\"fields\":null,\"requestId\":\"" + UUID.randomUUID().toString().substring(0, 8)
                + "\",\"at\":\"" + Instant.now() + "\"}");
    }
}
