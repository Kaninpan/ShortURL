package project.shorturl.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class PasswordPolicy {

    private static final Pattern STRONG_PASSWORD =
            Pattern.compile("(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,72}");

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null
                || !STRONG_PASSWORD.matcher(password).matches()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be 8-72 characters with upper, lower, numeric, and special characters");
        }
    }
}
