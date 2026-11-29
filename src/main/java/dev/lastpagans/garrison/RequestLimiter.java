package dev.lastpagans.garrison;

import java.util.HashMap;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Fixed server-tick windows for authenticated player requests. */
public final class RequestLimiter {
    public enum Kind {
        SYNC(2), LIGHT(8), EXPENSIVE(4);
        final int limit;
        Kind(int limit) { this.limit = limit; }
    }

    private static final int WINDOW_TICKS = 20;
    private static final int TOTAL_LIMIT = 12;
    private static final int SYNC_TARGET_COOLDOWN_TICKS = 100;
    private final Map<UUID, Window> players = new HashMap<>();

    public synchronized boolean allow(UUID player, Kind kind, long tick) {
        if (player == null || kind == null) return false;
        Window window = players.computeIfAbsent(player, ignored -> new Window(tick));
        if (tick < window.started || tick - window.started >= WINDOW_TICKS) window.reset(tick);
        int index = kind.ordinal();
        if (window.total >= TOTAL_LIMIT || window.counts[index] >= kind.limit) return false;
        window.total++;
        window.counts[index]++;
        return true;
    }

    public synchronized void remove(UUID player) { players.remove(player); }
    public synchronized void clear() { players.clear(); }
    public synchronized boolean allowSyncTargets(UUID player, Collection<UUID> targets, long tick) {
        if (player == null || targets == null || targets.isEmpty()) return false;
        Window window = players.computeIfAbsent(player, ignored -> new Window(tick));
        window.syncTargets.entrySet().removeIf(entry -> tick < entry.getValue()
                || tick - entry.getValue() >= SYNC_TARGET_COOLDOWN_TICKS);
        for (UUID target : targets) if (target == null || window.syncTargets.containsKey(target)) return false;
        for (UUID target : targets) window.syncTargets.put(target, tick);
        return true;
    }
    synchronized int trackedPlayers() { return players.size(); }

    private static final class Window {
        long started;
        int total;
        final int[] counts = new int[Kind.values().length];
        final Map<UUID, Long> syncTargets = new HashMap<>();
        Window(long started) { this.started = started; }
        void reset(long tick) {
            started = tick;
            total = 0;
            java.util.Arrays.fill(counts, 0);
        }
    }
}
