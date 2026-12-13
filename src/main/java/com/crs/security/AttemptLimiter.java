package com.crs.security;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class AttemptLimiter {
    private static final long WINDOW_MS = 15 * 60 * 1000L;

    // key -> { number of tries, time when the counter resets }
    private final Map<String, long[]> tries = new ConcurrentHashMap<>();

    public boolean tryAcquire(String key, int max) {
        long now = System.currentTimeMillis();
        if (tries.size() > 10_000) tries.values().removeIf(e -> now > e[1]);

        boolean[] allowed = {true};
        tries.compute(key, (k, entry) -> {
            if (entry == null || now > entry[1]) return new long[]{1, now + WINDOW_MS};
            if (entry[0] >= max) {
                allowed[0] = false;
                return entry;
            }
            entry[0]++;
            if (entry[0] >= max) entry[1] = now + WINDOW_MS;
            return entry;
        });
        return allowed[0];
    }

    public void release(String key) {
        tries.computeIfPresent(key, (k, entry) -> {
            entry[0]--;
            return entry[0] <= 0 ? null : entry;
        });
    }

    public void reset(String key) {
        tries.remove(key);
    }
}