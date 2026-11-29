package dev.lastpagans.garrison;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class GarrisonData {
    public static final int MAX_POSTS = 256;
    public static final int DEFAULT_COLOR = GarrisonPalette.DEFAULT_COLOR;
    public static final int COLOR_COUNT = GarrisonPalette.RGB.length;
    public final UUID group;
    public final UUID owner;
    public int color = DEFAULT_COLOR;
    public boolean autoFill;
    public boolean holdPosts = true;
    public boolean deployed;
    public final List<Post> posts = new ArrayList<>();
    public final Map<UUID, Post> assignments = new HashMap<>();
    public GarrisonData(UUID group, UUID owner) {
        this.group = Objects.requireNonNull(group, "group");
        this.owner = Objects.requireNonNull(owner, "owner");
    }
    public void reindex() {
        assignments.clear();
        for (Post p : posts) if (p.recruit != null) {
            if (assignments.putIfAbsent(p.recruit, p) != null) {
                p.recruit = null; p.active = false; p.state = State.VACANT;
            }
        }
    }
    public void clearPosts() {
        posts.clear();
        assignments.clear();
        deployed = false;
    }
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Group", group); tag.putUUID("Owner", owner);
        tag.putInt("Color", color);
        tag.putBoolean("AutoFill", autoFill); tag.putBoolean("HoldPosts", holdPosts);
        tag.putBoolean("Deployed", deployed);
        ListTag list = new ListTag();
        int count = Math.min(posts.size(), MAX_POSTS);
        for (int i = 0; i < count; i++) list.add(posts.get(i).save());
        if (posts.size() > MAX_POSTS)
            GarrisonSecurity.dataWarning("Garrison {} has {} posts; only the supported first {} can be saved", group, posts.size(), MAX_POSTS);
        tag.put("Posts", list);
        return tag;
    }
    public static GarrisonData load(CompoundTag tag) {
        UUID group = requiredUuid(tag, "Group"), owner = requiredUuid(tag, "Owner");
        GarrisonData data = new GarrisonData(group, owner);
        int color = tag.getInt("Color");
        data.color = color >= 0 && color < COLOR_COUNT ? color : DEFAULT_COLOR;
        data.autoFill = tag.getBoolean("AutoFill");
        data.holdPosts = !tag.contains("HoldPosts") || tag.getBoolean("HoldPosts");
        data.deployed = tag.getBoolean("Deployed");
        Tag rawPosts = tag.get("Posts");
        if (rawPosts != null && !(rawPosts instanceof ListTag))
            throw new IllegalArgumentException("Posts is not a list for garrison " + group);
        ListTag posts = rawPosts instanceof ListTag list ? list : new ListTag();
        if (!posts.isEmpty() && posts.getElementType() != Tag.TAG_COMPOUND)
            throw new IllegalArgumentException("Posts has the wrong element type for garrison " + group);
        if (posts.size() > MAX_POSTS)
            GarrisonSecurity.dataWarning("Garrison {} contains {} saved posts; loading the supported first {}", group, posts.size(), MAX_POSTS);
        Set<UUID> ids = new HashSet<>();
        Set<String> positions = new HashSet<>();
        for (int i = 0; i < Math.min(posts.size(), MAX_POSTS); i++) {
            try {
                Post post = Post.load(posts.getCompound(i));
                String positionKey = post.dimension + "@" + post.position.asLong();
                if (!ids.add(post.id) || !positions.add(positionKey)) {
                    GarrisonSecurity.dataWarning("Ignoring duplicate post {} in garrison {}", post.id, group);
                    continue;
                }
                data.posts.add(post);
            } catch (RuntimeException malformed) {
                GarrisonSecurity.dataWarning("Ignoring malformed post {} in garrison {}: {}", i, group, malformed.getMessage());
            }
        }
        data.reindex(); return data;
    }
    private static UUID requiredUuid(CompoundTag tag, String key) {
        if (!tag.hasUUID(key)) throw new IllegalArgumentException("Missing " + key + " UUID");
        try { return tag.getUUID(key); }
        catch (RuntimeException malformed) { throw new IllegalArgumentException("Malformed " + key + " UUID", malformed); }
    }
    public enum State { VACANT, MOVING, OCCUPIED, ABSENT, RELEASED }
    public static final class Post {
        public final UUID id;
        public final ResourceLocation dimension;
        public final BlockPos position;
        public final float facing;
        public final PostType type;
        public UUID recruit;
        public boolean active;
        public long nextPathTick; // Runtime retry budget; deliberately not saved or synced.
        public State state = State.VACANT;
        public Post(UUID id, ResourceLocation dimension, BlockPos position, float facing, PostType type) {
            this.id = Objects.requireNonNull(id, "id");
            this.dimension = Objects.requireNonNull(dimension, "dimension");
            this.position = Objects.requireNonNull(position, "position").immutable();
            this.facing = Float.isFinite(facing) ? ((facing % 360) + 360) % 360 : 0;
            this.type = Objects.requireNonNull(type, "type");
        }
        public Vec3 center() { return Vec3.atBottomCenterOf(position); }
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id); tag.putString("Dimension", dimension.toString());
            tag.putLong("Position", position.asLong()); tag.putFloat("Facing", facing);
            tag.putString("Type", type.name()); tag.putString("State", state.name());
            tag.putBoolean("Active", active);
            if (recruit != null) tag.putUUID("Recruit", recruit);
            return tag;
        }
        static Post load(CompoundTag tag) {
            UUID id;
            try { id = requiredUuid(tag, "Id"); }
            catch (IllegalArgumentException malformed) {
                id = UUID.randomUUID();
                GarrisonSecurity.dataWarning("Recovered post with a new identifier: {}", malformed.getMessage());
            }
            ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
            if (dimension == null) throw new IllegalArgumentException("Invalid post dimension");
            if (!tag.contains("Position", Tag.TAG_LONG)) throw new IllegalArgumentException("Missing post position");
            float facing = tag.getFloat("Facing");
            if (!Float.isFinite(facing)) {
                facing = 0; GarrisonSecurity.dataWarning("Recovered post {} with non-finite facing", id);
            }
            facing = ((facing % 360) + 360) % 360;
            PostType type;
            try { type = PostType.valueOf(tag.getString("Type")); }
            catch (IllegalArgumentException unknown) {
                type = PostType.ANY; GarrisonSecurity.dataWarning("Recovered post {} with unknown type", id);
            }
            Post p = new Post(id, dimension, BlockPos.of(tag.getLong("Position")), facing, type);
            if (tag.hasUUID("Recruit")) {
                try { p.recruit = tag.getUUID("Recruit"); }
                catch (RuntimeException malformed) {
                    p.recruit = null; GarrisonSecurity.dataWarning("Recovered post {} with malformed recruit UUID", id);
                }
            }
            p.active = tag.getBoolean("Active");
            if (tag.contains("State", Tag.TAG_STRING)) {
                try { p.state = State.valueOf(tag.getString("State")); }
                catch (IllegalArgumentException unknown) {
                    p.state = p.recruit == null ? State.VACANT : State.ABSENT;
                    GarrisonSecurity.dataWarning("Recovered post {} with unknown state", id);
                }
            }
            if (p.recruit == null) p.active = false;
            return p;
        }
    }
}
