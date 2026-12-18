package ru.tehnosklad.server.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Любая ошибка превращается в аккуратный JSON без трассировки и внутренних деталей.
 * Неожиданные ошибки логируются с requestId, клиент получает только этот идентификатор.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private ResponseEntity<ErrorBody> body(HttpStatus s, String code, String msg, Map<String, String> fields) {
        return ResponseEntity.status(s).body(new ErrorBody(code, msg, fields, UUID.randomUUID().toString().substring(0, 8), Instant.now()));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorBody> api(ApiException e) { return body(e.status(), e.code(), e.getMessage(), null); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> invalid(MethodArgumentNotValidException e) {
        Map<String, String> f = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(x -> f.putIfAbsent(x.getField(), x.getDefaultMessage()));
        return body(HttpStatus.BAD_REQUEST, "VALIDATION", "Проверьте выделенные поля", f);
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class})
    ResponseEntity<ErrorBody> invalidParams(Exception e) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION", "Недопустимые параметры запроса", null);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ResponseEntity<ErrorBody> unreadable(Exception e) {
        return body(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Некорректный запрос", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErrorBody> media(Exception e) {
        return body(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA", "Неподдерживаемый формат данных", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorBody> method(Exception e) { return body(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Метод не поддерживается", null); }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorBody> notFound(Exception e) { return body(HttpStatus.NOT_FOUND, "NOT_FOUND", "Адрес не найден", null); }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    ResponseEntity<ErrorBody> denied(Exception e) { return body(HttpStatus.FORBIDDEN, "FORBIDDEN", "Недостаточно прав для этого действия", null); }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorBody> integrity(DataIntegrityViolationException e, HttpServletRequest r) {
        log.warn("Нарушение ограничения БД на {} {}: {}", r.getMethod(), r.getRequestURI(), e.getMostSpecificCause().getMessage());
        return body(HttpStatus.CONFLICT, "CONSTRAINT", "Данные противоречат ограничениям базы данных", null);
    }

    /** Ошибка из процедуры или триггера БД (SQLSTATE TS4xx): статус — из кода, сообщение — из MESSAGE, машинный код — из HINT. */
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErrorBody> database(DataAccessException e, HttpServletRequest r) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PSQLException p && p.getSQLState() != null && p.getSQLState().startsWith("TS4") && p.getServerErrorMessage() != null) {
                HttpStatus s = HttpStatus.resolve(Integer.parseInt(p.getSQLState().substring(2)));
                ServerErrorMessage m = p.getServerErrorMessage();
                return body(s == null ? HttpStatus.BAD_REQUEST : s, m.getHint() == null ? "BAD_REQUEST" : m.getHint(), m.getMessage(), null);
            }
        }
        return unexpected(e, r);
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    ResponseEntity<ErrorBody> dbDown(Exception e) {
        log.error("База данных недоступна", e);
        return body(HttpStatus.SERVICE_UNAVAILABLE, "DB_UNAVAILABLE", "База данных временно недоступна", null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception e, HttpServletRequest r) {
        ResponseEntity<ErrorBody> b = body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Внутренняя ошибка сервера", null);
        log.error("Ошибка {} на {} {}", b.getBody().requestId(), r.getMethod(), r.getRequestURI(), e);
        return b;
    }
}
