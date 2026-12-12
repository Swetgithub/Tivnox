package com.tivnox.server.identity;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class UserDirectory {

    private final JdbcTemplate jdbc;

    public UserDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String email(UUID userId) {
        return jdbc.queryForObject("select email from users where id = ?", String.class, userId);
    }
}
