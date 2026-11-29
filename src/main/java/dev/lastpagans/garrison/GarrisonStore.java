package dev.lastpagans.garrison;

import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

public final class GarrisonStore extends SavedData {
    private static final int SCHEMA = 2;
    static final int MAX_GROUPS = 4096;
    private static final Map<MinecraftServer, GarrisonStore> CACHE = new WeakHashMap<>();
    final Map<UUID, GarrisonData> groups = new LinkedHashMap<>();
    static GarrisonStore get(MinecraftServer server) {
        synchronized (CACHE) {
            return CACHE.computeIfAbsent(server, ignored -> server.overworld().getDataStorage()
                    .computeIfAbsent(GarrisonStore::load, GarrisonStore::new, "recruits_garrisons"));
        }
    }
    static void unload(MinecraftServer server) { synchronized (CACHE) { CACHE.remove(server); } }
    static GarrisonStore load(CompoundTag tag) {
        int schema = tag.getInt("Schema");
        if (schema > SCHEMA) throw new IllegalStateException("Unsupported garrison data schema " + schema);
        Tag rawGroups = tag.get("Groups");
        if (rawGroups == null && !tag.isEmpty()) throw new IllegalStateException("Garrison Groups value is missing");
        if (rawGroups != null && !(rawGroups instanceof ListTag))
            throw new IllegalStateException("Garrison Groups value is not a list");
        GarrisonStore store = new GarrisonStore();
        ListTag groups = rawGroups instanceof ListTag list ? list : new ListTag();
        if (!groups.isEmpty() && groups.getElementType() != Tag.TAG_COMPOUND)
            throw new IllegalStateException("Garrison Groups list has the wrong element type");
        if (groups.size() > MAX_GROUPS)
            GarrisonSecurity.dataWarning("Garrison store contains {} groups; loading the supported first {}", groups.size(), MAX_GROUPS);
        for (int i = 0; i < Math.min(groups.size(), MAX_GROUPS); i++) {
            try {
                GarrisonData data = GarrisonData.load(groups.getCompound(i));
                if (store.groups.putIfAbsent(data.group, data) != null)
                    GarrisonSecurity.dataWarning("Ignoring duplicate saved garrison {}", data.group);
            } catch (RuntimeException malformed) {
                GarrisonSecurity.dataWarning("Ignoring malformed garrison entry {}: {}", i, malformed.getMessage());
            }
        }
        return store;
    }
    @Override public synchronized CompoundTag save(CompoundTag tag) {
        tag.putInt("Schema", SCHEMA);
        ListTag list = new ListTag(); groups.values().forEach(g -> list.add(g.save())); tag.put("Groups", list);
        return tag;
    }
}
