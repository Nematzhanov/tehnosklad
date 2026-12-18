package ru.tehnosklad.server.error;

import java.time.Instant;
import java.util.Map;

/** Единый формат ошибки для клиента. fields — ошибки по полям формы, если есть. */
public record ErrorBody(String code, String message, Map<String, String> fields, String requestId, Instant at) {}
