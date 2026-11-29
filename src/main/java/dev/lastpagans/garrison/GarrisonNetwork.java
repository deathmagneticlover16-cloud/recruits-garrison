package dev.lastpagans.garrison;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;
import java.util.function.*;

public final class GarrisonNetwork {
    private static final String VERSION = "4";
    private static final int MAX_GROUPS_PER_REQUEST = 32;
    private static final RequestLimiter LIMITER = new RequestLimiter();
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GarrisonMod.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);
    /** Installed by client setup; no client classes are loaded by dedicated servers. */
    public static Consumer<Sync> clientReceiver = packet -> {};
    public enum Action { SYNC, CONVERT, ADD, REMOVE, REMOVE_ALL, FILL, AUTO, HOLD, SET_COLOR, REMOVE_GROUP }
    public record Request(Action action, List<UUID> groups, BlockPos position, PostType type, boolean enabled, int color) {
        public Request {
            Objects.requireNonNull(action, "action");
            groups = List.copyOf(groups);
            Objects.requireNonNull(position, "position");
            Objects.requireNonNull(type, "type");
        }
        static Request decode(FriendlyByteBuf buf) {
            Action action = readBoundedEnum(buf, Action.values(), "action");
            int size = buf.readVarInt();
            if (size < 1 || size > MAX_GROUPS_PER_REQUEST) throw new IllegalArgumentException("Invalid group count");
            List<UUID> groups = new ArrayList<>(size);
            for (int i = 0; i < size; i++) groups.add(buf.readUUID());
            Request request = new Request(action, groups, buf.readBlockPos(),
                    readBoundedEnum(buf, PostType.values(), "post type"), buf.readBoolean(), buf.readVarInt());
            if (buf.isReadable()) throw new IllegalArgumentException("Trailing request data");
            return request;
        }
        void encode(FriendlyByteBuf buf) {
            if (groups.isEmpty() || groups.size() > MAX_GROUPS_PER_REQUEST) throw new IllegalArgumentException("Invalid group count");
            buf.writeEnum(action); buf.writeVarInt(groups.size()); groups.forEach(buf::writeUUID);
            buf.writeBlockPos(position); buf.writeEnum(type); buf.writeBoolean(enabled); buf.writeVarInt(color);
        }
        boolean validShape() {
            if (groups.isEmpty() || groups.size() > MAX_GROUPS_PER_REQUEST || new HashSet<>(groups).size() != groups.size()) return false;
            boolean single = action == Action.CONVERT || action == Action.ADD || action == Action.REMOVE
                    || action == Action.REMOVE_ALL || action == Action.SET_COLOR || action == Action.REMOVE_GROUP;
            if (single && groups.size() != 1) return false;
            if (action != Action.ADD && action != Action.REMOVE && !position.equals(BlockPos.ZERO)) return false;
            if (action != Action.ADD && type != PostType.ANY) return false;
            if (action != Action.AUTO && action != Action.HOLD && enabled) return false;
            return action == Action.SET_COLOR ? GarrisonPalette.valid(color) : color == GarrisonData.DEFAULT_COLOR;
        }
        RequestLimiter.Kind limitKind() {
            return switch (action) {
                case SYNC -> RequestLimiter.Kind.SYNC;
                case AUTO, HOLD, SET_COLOR -> RequestLimiter.Kind.LIGHT;
                default -> RequestLimiter.Kind.EXPENSIVE;
            };
        }
        void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context ctx = supplier.get();
            if (ctx.getDirection() != NetworkDirection.PLAY_TO_SERVER) { ctx.setPacketHandled(true); return; }
            ctx.enqueueWork(() -> {
                ServerPlayer player = ctx.getSender(); if (player == null) return;
                if (!validShape()) { GarrisonSecurity.reject(player, action, "invalid payload shape"); return; }
                if (!LIMITER.allow(player.getUUID(), limitKind(), player.getServer().getTickCount())) {
                    GarrisonSecurity.reject(player, action, "rate limit exceeded"); return;
                }
                GarrisonController.request(player, this);
            });
            ctx.setPacketHandled(true);
        }
    }
    public record Sync(UUID group, CompoundTag data) {
        static Sync decode(FriendlyByteBuf buf) {
            Sync sync = new Sync(buf.readUUID(), buf.readNbt());
            if (buf.isReadable()) throw new IllegalArgumentException("Trailing synchronization data");
            return sync;
        }
        void encode(FriendlyByteBuf buf) { buf.writeUUID(group); buf.writeNbt(data); }
        void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context ctx = supplier.get();
            if (ctx.getDirection() == NetworkDirection.PLAY_TO_CLIENT) ctx.enqueueWork(() -> clientReceiver.accept(this));
            ctx.setPacketHandled(true);
        }
    }
    public static void register() {
        CHANNEL.registerMessage(0, Request.class, Request::encode, Request::decode, Request::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Sync.class, Sync::encode, Sync::decode, Sync::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    static void sync(ServerPlayer player, UUID group, GarrisonData data) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Sync(group, data == null ? new CompoundTag() : data.save()));
    }
    static void disconnect(UUID player) {
        LIMITER.remove(player);
        GarrisonSecurity.forget(player);
    }
    static void resetSecurityState() { LIMITER.clear(); GarrisonSecurity.clear(); }
    static boolean allowSyncTargets(UUID player, Collection<UUID> groups, long tick) {
        return LIMITER.allowSyncTargets(player, groups, tick);
    }
    private static <E extends Enum<E>> E readBoundedEnum(FriendlyByteBuf buf, E[] values, String name) {
        int ordinal = buf.readVarInt();
        if (ordinal < 0 || ordinal >= values.length) throw new IllegalArgumentException("Invalid " + name);
        return values[ordinal];
    }
}
