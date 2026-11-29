package dev.lastpagans.garrison;

import com.talhanation.recruits.entities.AbstractRecruitEntity;
import net.minecraft.world.phys.Vec3;

/** Scoped final approach for active posts; normal Recruits orders keep native navigation. */
public final class PostMovement {
    private PostMovement() {}
    public static boolean reached(AbstractRecruitEntity r, GarrisonData.Post p) {
        return PostArrival.reached(r.getX(), r.getY(), r.getZ(), p.position.getX(), p.position.getY(), p.position.getZ());
    }
    public static boolean fullyInside(AbstractRecruitEntity r, GarrisonData.Post p) {
        var box = r.getBoundingBox();
        return PostArrival.fullyInside(box.minX, box.maxX, r.getY(), box.minZ, box.maxZ,
                p.position.getX(), p.position.getY(), p.position.getZ());
    }
    public static boolean startPath(AbstractRecruitEntity r, GarrisonData.Post p) {
        // Recruits' double-coordinate overload truncates negative coordinates and
        // allows a one-node reach radius. Use the exact saved block and zero radius.
        if (!r.level().hasChunkAt(p.position) || !r.level().getWorldBorder().isWithinBounds(p.position)
                || p.position.getY() < r.level().getMinBuildHeight()
                || p.position.getY() >= r.level().getMaxBuildHeight()) return false;
        return r.getNavigation().moveTo(r.getNavigation().createPath(p.position, 0), r.moveSpeed);
    }
    public static GarrisonData.Post activePost(AbstractRecruitEntity r) {
        GarrisonData g = GarrisonController.data(r);
        if (g == null) return null;
        GarrisonStore store = GarrisonStore.get(r.getServer());
        synchronized (store) {
            GarrisonData.Post p = store.groups.get(g.group) != g || !g.deployed ? null : g.assignments.get(r.getUUID());
            return p != null && p.active && p.dimension.equals(r.level().dimension().location()) ? p : null;
        }
    }
    public static void tick(AbstractRecruitEntity r, GarrisonData.Post p) {
        // Keep approaching after the broader occupation check succeeds. This makes
        // the whole recruit footprint enter the slot before movement is released.
        if (fullyInside(r, p)) {
            if (!r.getNavigation().isDone()) r.getNavigation().stop();
            if (r.getShouldMovePos()) GarrisonController.internal(() -> {
                r.setShouldMovePos(false); r.clearMovePos(); r.reachedMovePos = true;
            });
            return;
        }
        Vec3 target = p.center();
        double dx = target.x - r.getX(), dy = target.y - r.getY(), dz = target.z - r.getZ();
        // Navigation may declare its last waypoint reached before the soldier is fully
        // inside the marked block. Walk the last step through native MoveControl.
        // Check the swept body volume first so this cannot cut through wall corners.
        if (!r.isPassenger() && dx * dx + dz * dz <= 2.25 && Math.abs(dy) <= 0.5
                && r.level().noCollision(r, r.getBoundingBox().expandTowards(dx, 0, dz).deflate(0.01))) {
            if (!r.getNavigation().isDone()) r.getNavigation().stop();
            r.getMoveControl().setWantedPosition(target.x, target.y, target.z, r.moveSpeed);
            return;
        }
        long now = r.level().getGameTime();
        if (now >= p.nextPathTick) {
            boolean started = startPath(r, p);
            p.nextPathTick = now + (started ? 20 : 40);
        }
    }
}
