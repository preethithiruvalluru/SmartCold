package com.smartcold.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.smartcold.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Stops programs that try thousands of passwords. The counters are only in memory. */
@Component
public class LoginLimiter {

    private static final Duration PERIOD = Duration.ofMinutes(15);
    private static final int MOST_PER_ACCOUNT = 10;
    private static final int MOST_PER_ADDRESS = 40;
    private static final int MOST_COUNTERS = 10_000;

    private record Counter(int wrong, Instant start) {
    }

    private final Clock clock;
    private final Map<String, Counter> counters = new LinkedHashMap<>();

    @Autowired
    public LoginLimiter() {
        this(Clock.systemUTC());
    }

    LoginLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Call this before the password is checked. The account is counted per internet address,
     * so a stranger cannot lock out the real user.
     */
    public synchronized void check(String address, String email) {
        if (wrong(accountKey(address, email)) >= MOST_PER_ACCOUNT || wrong(address) >= MOST_PER_ADDRESS) {
            throw ApiException.tooManyRequests("Too many wrong passwords. Please try again in 15 minutes.");
        }
    }

    public synchronized void wrongPassword(String address, String email) {
        for (String key : List.of(accountKey(address, email), address)) {
            Counter old = current(key);
            counters.remove(key);           // put it at the end, so the oldest counters are first
            counters.put(key, old == null ? new Counter(1, clock.instant())
                    : new Counter(old.wrong() + 1, old.start()));
        }
        while (counters.size() > MOST_COUNTERS) {
            counters.remove(counters.keySet().iterator().next());
        }
    }

    public synchronized void success(String address, String email) {
        counters.remove(accountKey(address, email));
    }

    private int wrong(String key) {
        Counter counter = current(key);
        return counter == null ? 0 : counter.wrong();
    }

    private Counter current(String key) {
        Counter counter = counters.get(key);
        return counter == null || counter.start().plus(PERIOD).isBefore(clock.instant()) ? null : counter;
    }

    private static String accountKey(String address, String email) {
        return address + " " + email.trim().toLowerCase(Locale.ROOT);
    }
}
