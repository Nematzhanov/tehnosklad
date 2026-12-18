package ru.tehnosklad.server.security;

/** Пользователь текущего запроса, восстановленный по токену сеанса. */
public record CurrentUser(int id, String login, String fullName, String role, String tokenHash, boolean mustChangePassword) {
    public boolean isAdmin() { return "ADMIN".equals(role); }
}
