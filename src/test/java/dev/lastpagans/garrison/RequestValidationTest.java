package dev.lastpagans.garrison;

import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.UUID;

import static dev.lastpagans.garrison.GarrisonNetwork.Action.*;

public final class RequestValidationTest {
    private static int checks;
    private static void check(boolean condition, String description) {
        checks++; if (!condition) throw new AssertionError(description);
    }
    private static GarrisonNetwork.Request request(GarrisonNetwork.Action action, List<UUID> groups,
            BlockPos position, PostType type, boolean enabled, int color) {
        return new GarrisonNetwork.Request(action, groups, position, type, enabled, color);
    }
    public static void main(String[] args) {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        check(request(SYNC, List.of(first, second), BlockPos.ZERO, PostType.ANY, false, 0).validShape(), "Canonical sync accepted");
        check(!request(SYNC, List.of(first, first), BlockPos.ZERO, PostType.ANY, false, 0).validShape(), "Duplicate groups rejected");
        check(!request(CONVERT, List.of(first, second), BlockPos.ZERO, PostType.ANY, false, 0).validShape(), "Single-group action cannot be batched");
        check(!request(FILL, List.of(first), new BlockPos(1, 2, 3), PostType.ANY, false, 0).validShape(), "Unused coordinates must be canonical");
        check(!request(FILL, List.of(first), BlockPos.ZERO, PostType.BOWMAN, false, 0).validShape(), "Unused post type must be canonical");
        check(!request(FILL, List.of(first), BlockPos.ZERO, PostType.ANY, true, 0).validShape(), "Unused boolean must be canonical");
        check(!request(FILL, List.of(first), BlockPos.ZERO, PostType.ANY, false, 4).validShape(), "Unused color must be canonical");
        check(request(ADD, List.of(first), new BlockPos(1, 2, 3), PostType.BOWMAN, false, 0).validShape(), "Post placement payload accepted");
        check(request(SET_COLOR, List.of(first), BlockPos.ZERO, PostType.ANY, false, GarrisonPalette.DEFAULT_COLOR).validShape(), "Valid color accepted");
        check(!request(SET_COLOR, List.of(first), BlockPos.ZERO, PostType.ANY, false, -1).validShape(), "Negative color rejected");
        System.out.println("PASS: " + checks + " request validation checks");
    }
}
