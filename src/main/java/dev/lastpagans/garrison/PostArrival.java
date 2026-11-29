package dev.lastpagans.garrison;

/** Pure geometry shared by post movement and occupation checks. */
public final class PostArrival {
    private static final double OCCUPATION_MARGIN = 0.05;
    private static final double HEIGHT_TOLERANCE = 0.25;
    private PostArrival() {}

    /**
     * A recruit occupies a post once its feet are well inside the saved block.
     * The small edge margin rejects an entity whose position still belongs to a
     * neighbouring block while tolerating normal MoveControl stopping error.
     */
    public static boolean reached(double x, double y, double z, int blockX, int feetY, int blockZ) {
        return x >= blockX + OCCUPATION_MARGIN && x <= blockX + 1 - OCCUPATION_MARGIN
                && z >= blockZ + OCCUPATION_MARGIN && z <= blockZ + 1 - OCCUPATION_MARGIN
                && Math.abs(y - feetY) <= HEIGHT_TOLERANCE;
    }

    /** True only when the recruit's complete horizontal footprint is in the post. */
    public static boolean fullyInside(double minX, double maxX, double y, double minZ, double maxZ,
                                      int blockX, int feetY, int blockZ) {
        return minX >= blockX && maxX <= blockX + 1
                && minZ >= blockZ && maxZ <= blockZ + 1
                && Math.abs(y - feetY) <= HEIGHT_TOLERANCE;
    }
}
