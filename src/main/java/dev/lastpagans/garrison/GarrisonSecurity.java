package dev.lastpagans.garrison;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Central, rate-limited security and data-integrity reporting. */
final class GarrisonSecurity {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LOG_INTERVAL_TICKS = 100;
    private static final int MAX_DATA_WARNINGS = 100;
    private static final Map<UUID, Long> LAST_REJECTION = new HashMap<>();
    private static int dataWarnings;

    private GarrisonSecurity() {}

    static void reject(ServerPlayer player, GarrisonNetwork.Action action, String reason) {
        long tick = player.getServer() == null ? 0 : player.getServer().getTickCount();
        synchronized (LAST_REJECTION) {
            long previous = LAST_REJECTION.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2);
            if (tick >= previous && tick - previous < LOG_INTERVAL_TICKS) return;
            LAST_REJECTION.put(player.getUUID(), tick);
        }
        LOGGER.warn("Rejected garrison request: player={} uuid={} action={} reason={}",
                player.getGameProfile().getName(), player.getUUID(), action, reason);
    }

    static void audit(ServerPlayer player, GarrisonNetwork.Action action, UUID group) {
        LOGGER.info("Garrison change: player={} uuid={} action={} group={}",
                player.getGameProfile().getName(), player.getUUID(), action, group);
    }

    static void dataWarning(String message, Object... arguments) {
        synchronized (LAST_REJECTION) {
            if (dataWarnings >= MAX_DATA_WARNINGS) {
                if (dataWarnings == MAX_DATA_WARNINGS) {
                    dataWarnings++;
                    LOGGER.warn("Further garrison data/integration warnings are suppressed for this server run");
                }
                return;
            }
            dataWarnings++;
        }
        LOGGER.warn(message, arguments);
    }

    static void forget(UUID player) {
        synchronized (LAST_REJECTION) { LAST_REJECTION.remove(player); }
    }
    static void clear() {
        synchronized (LAST_REJECTION) { LAST_REJECTION.clear(); dataWarnings = 0; }
    }
}
