package com.smartcold.config;

import java.io.Console;
import java.util.Arrays;
import java.util.List;

import com.smartcold.entity.User;
import com.smartcold.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Gives the sample users a password of your choice the first time the server starts. */
@Component
@RequiredArgsConstructor
@Slf4j
public class DemoPasswordInitializer implements ApplicationRunner {

    private static final String NOT_SET = "NOT_SET";
    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 72;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SmartColdProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<User> waiting = users.findByPasswordHash(NOT_SET);
        if (waiting.isEmpty()) {
            return;
        }
        String password = properties.demoPassword();
        if (password == null || password.isBlank()) {
            password = askTwice(System.console());
        }
        if (!hasGoodLength(password.length())) {
            log.warn("Demo users still have no password. Restart and choose one with 8 to 72 characters.");
            return;
        }
        String hash = passwordEncoder.encode(password);
        waiting.forEach(user -> user.setPasswordHash(hash));
        log.info("Password set for {} demo users", waiting.size());
    }

    private static boolean hasGoodLength(int length) {
        return length >= MIN_LENGTH && length <= MAX_LENGTH;
    }

    /** Asks for the password two times, so a typing mistake cannot lock you out. */
    private static String askTwice(Console console) {
        for (int attempt = 0; console != null && attempt < 5; attempt++) {
            char[] first = console.readPassword(
                    "Choose a password for the demo users (8 or more characters, Enter to skip): ");
            if (first == null || first.length == 0) {
                return "";
            }
            if (!hasGoodLength(first.length)) {
                console.printf("This password has %d characters. It needs 8 to 72. Try again.%n", first.length);
                continue;
            }
            char[] second = console.readPassword("Type it again: ");
            if (Arrays.equals(first, second)) {
                return new String(first);
            }
            console.printf("The two passwords are different. Try again.%n");
        }
        return "";
    }
}
