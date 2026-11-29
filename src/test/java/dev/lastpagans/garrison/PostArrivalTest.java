package dev.lastpagans.garrison;

public final class PostArrivalTest {
    private static int checks;
    private static void check(boolean condition, String description) {
        checks++; if (!condition) throw new AssertionError(description);
    }
    public static void main(String[] args) {
        check(PostArrival.reached(10.5, 65, 20.5, 10, 65, 20), "Marked block center is occupied");
        check(PostArrival.reached(10.94, 65, 20.94, 10, 65, 20), "Most of the marked block counts as occupied");
        check(!PostArrival.reached(9.9, 65, 20.5, 10, 65, 20), "Adjacent block is never occupied");
        check(!PostArrival.reached(10.01, 65, 20.01, 10, 65, 20), "Must finish approach inside block");
        check(!PostArrival.reached(10.5, 64, 20.5, 10, 65, 20), "Below post is not occupied");
        check(!PostArrival.reached(10.5, 66, 20.5, 10, 65, 20), "Above post is not occupied");
        check(PostArrival.reached(-10.5, 65, -20.5, -11, 65, -21), "Negative-coordinate block center");
        check(!PostArrival.reached(-9.9, 65, -20.5, -11, 65, -21), "Negative coordinates do not truncate into wrong block");
        check(PostArrival.fullyInside(10.2, 10.8, 65, 20.2, 20.8, 10, 65, 20), "Whole recruit footprint is inside");
        check(!PostArrival.fullyInside(9.99, 10.59, 65, 20.2, 20.8, 10, 65, 20), "Footprint crossing an edge is not fully inside");
        System.out.println("PASS: " + checks + " arrival checks");
    }
}
