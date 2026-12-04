package com.smartbus.service;

import com.smartbus.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/** Blocks a user name for a while after too many wrong passwords (slows down password guessing). */
public class LoginThrottle {
    private static final class Entry { int failures; Instant lockedUntil; }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final int maxFailures;
    private final int lockSeconds;
    private final Clock clock;

    public LoginThrottle(int maxFailures, int lockSeconds, Clock clock) {
        this.maxFailures = maxFailures;
        this.lockSeconds = lockSeconds;
        this.clock = clock;
    }

    public void check(String key) {
        Entry e = entries.get(key);
        if (e != null && e.lockedUntil != null) {
            Instant now = clock.instant();
            if (now.isBefore(e.lockedUntil)) {
                throw ApiException.tooMany("Too many wrong passwords. Try again later.", Math.max(1, e.lockedUntil.getEpochSecond() - now.getEpochSecond()));
            }
            entries.remove(key);
        }
    }

    public void failure(String key) {
        Entry e = entries.computeIfAbsent(key, k -> new Entry());
        synchronized (e) {
            e.failures++;
            if (e.failures >= maxFailures) e.lockedUntil = clock.instant().plusSeconds(lockSeconds);
        }
    }

    public void success(String key) {
        entries.remove(key);
    }
}
