package dev.lastpagans.garrison;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.lastpagans.garrison.RequestLimiter.Kind.*;

public final class RequestLimiterTest {
    private static int checks;
    private static void check(boolean condition, String description) {
        checks++; if (!condition) throw new AssertionError(description);
    }
    public static void main(String[] args) {
        RequestLimiter limiter = new RequestLimiter();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        check(limiter.allow(first, SYNC, 100), "First synchronization allowed");
        check(limiter.allow(first, SYNC, 100), "Second synchronization allowed");
        check(!limiter.allow(first, SYNC, 100), "Synchronization spam rejected");
        check(limiter.allow(second, SYNC, 100), "Players have independent limits");
        check(limiter.allow(first, EXPENSIVE, 100), "Expensive action has a separate budget");
        check(limiter.allow(first, EXPENSIVE, 100), "Second expensive action allowed");
        check(limiter.allow(first, EXPENSIVE, 100), "Third expensive action allowed");
        check(limiter.allow(first, EXPENSIVE, 100), "Fourth expensive action allowed");
        check(!limiter.allow(first, EXPENSIVE, 100), "Expensive action spam rejected");
        check(limiter.allow(first, SYNC, 120), "New tick window resets limits");
        check(limiter.allow(first, LIGHT, 119), "Backward time resets safely");
        UUID group = UUID.randomUUID();
        check(limiter.allowSyncTargets(first, java.util.List.of(group), 120), "First target synchronization allowed");
        check(!limiter.allowSyncTargets(first, java.util.List.of(group), 121), "Target replay rejected");
        check(limiter.allowSyncTargets(first, java.util.List.of(group), 220), "Target cooldown expires");
        UUID concurrentPlayer = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(16);
        AtomicInteger accepted = new AtomicInteger();
        for (int i = 0; i < 16; i++) new Thread(() -> {
            try { start.await(); if (limiter.allow(concurrentPlayer, EXPENSIVE, 300)) accepted.incrementAndGet(); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            finally { done.countDown(); }
        }).start();
        start.countDown();
        try { done.await(); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
        check(accepted.get() == 4, "Concurrent requests cannot exceed the atomic budget");
        limiter.remove(concurrentPlayer);
        limiter.remove(first);
        check(limiter.trackedPlayers() == 1, "Disconnect cleanup removes limiter state");
        check(!limiter.allow(null, LIGHT, 120), "Missing identity rejected");
        System.out.println("PASS: " + checks + " request limiter checks");
    }
}
