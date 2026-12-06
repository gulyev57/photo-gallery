package com.photogallery.backend.admin;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Missing rows are active USER accounts; registration cannot set these fields. */
@Service
public class AccountStatusService {
    private final JdbcTemplate jdbc;

    public AccountStatusService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record SecurityStatus(String role, boolean suspended) {}

    public boolean suspended(String username) {
        if (username == null) return false;
        List<Boolean> rows = jdbc.queryForList(
            "SELECT COALESCE(s.suspended, 0) FROM users u LEFT JOIN user_security s ON s.user_id = u.id WHERE u.username = ?",
            Boolean.class, username);
        return rows.isEmpty() || Boolean.TRUE.equals(rows.get(0));
    }

    public String role(String username) {
        return status(username).role();
    }

    public SecurityStatus status(String username) {
        if (username == null) return new SecurityStatus("USER", false);
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT COALESCE(s.role, 'USER') AS role, COALESCE(s.suspended, 0) AS suspended " +
            "FROM users u LEFT JOIN user_security s ON s.user_id = u.id WHERE u.username = ?",
            username);
        if (rows.isEmpty()) return new SecurityStatus("USER", true);
        Map<String, Object> row = rows.get(0);
        String role = "ADMIN".equals(row.get("role")) ? "ADMIN" : "USER";
        Object susp = row.get("suspended");
        boolean isSuspended = susp instanceof Boolean b ? b : (susp instanceof Number n && n.intValue() != 0);
        return new SecurityStatus(role, isSuspended);
    }
}
