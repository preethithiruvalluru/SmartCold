package com.smartcold.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.*;

import com.smartcold.exception.ApiException;
import org.junit.jupiter.api.Test;

class LoginLimiterTest {

    private Instant now = Instant.parse("2026-12-24T10:00:00Z");
    private final LoginLimiter limiter = new LoginLimiter(new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    });

    @Test
    void blocksAfterTenWrongPasswordsForFifteenMinutes() {
        wrong(10, "1.1.1.1", "A@x.example");
        assertThatThrownBy(() -> limiter.check("1.1.1.1", "a@x.example ")).isInstanceOf(ApiException.class);
        // The real user, at another address, is not blocked
        assertThatCode(() -> limiter.check("2.2.2.2", "a@x.example")).doesNotThrowAnyException();
        now = now.plus(Duration.ofMinutes(16));
        assertThatCode(() -> limiter.check("1.1.1.1", "a@x.example")).doesNotThrowAnyException();
    }

    @Test
    void theRightPasswordResetsTheCounter() {
        wrong(9, "1.1.1.1", "a@x.example");
        limiter.success("1.1.1.1", "a@x.example");
        wrong(9, "1.1.1.1", "a@x.example");
        assertThatCode(() -> limiter.check("1.1.1.1", "a@x.example")).doesNotThrowAnyException();
    }

    @Test
    void oneAddressCannotTryManyAccounts() {
        for (int i = 0; i < 40; i++) {
            limiter.wrongPassword("1.1.1.1", "user" + i + "@x.example");
        }
        assertThatThrownBy(() -> limiter.check("1.1.1.1", "new@x.example")).isInstanceOf(ApiException.class);
    }

    private void wrong(int times, String address, String email) {
        for (int i = 0; i < times; i++) {
            limiter.check(address, email);
            limiter.wrongPassword(address, email);
        }
    }
}
