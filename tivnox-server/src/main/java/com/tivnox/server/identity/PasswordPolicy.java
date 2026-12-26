package com.tivnox.server.identity;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.tivnox.server.shared.ApiException;

@Component
public class PasswordPolicy {

    private final PasswordEncoder encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final Set<String> common = new HashSet<>();

    public PasswordPolicy() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("common-passwords.txt").getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    common.add(line.trim().toLowerCase());
                }
            }
        } catch (Exception exception) {
            throw new IllegalStateException("common password list is missing", exception);
        }
    }

    public PasswordEncoder encoder() {
        return encoder;
    }

    public void check(String password) {
        if (!accepts(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "Password does not meet the policy.");
        }
    }

    public boolean accepts(String password) {
        return password != null && password.length() >= 12 && !common.contains(password.toLowerCase());
    }

    public void requireStartupPassword(String password) {
        if (!accepts(password)) {
            throw new IllegalStateException(
                    "TIVNOX_SUPERADMIN_PASSWORD does not meet the password policy: use at least 12 characters that are not a common password.");
        }
    }
}
