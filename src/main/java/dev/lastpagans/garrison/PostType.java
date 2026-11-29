package dev.lastpagans.garrison;

import com.talhanation.recruits.entities.*;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

public enum PostType {
    ANY, RANGED, MELEE, BOWMAN, CROSSBOWMAN, SHIELDMAN, RECRUIT;
    private static final Map<PostType, Predicate<AbstractRecruitEntity>> RULES = new EnumMap<>(PostType.class);
    private static final EnumSet<PostType> WARNED_RULES = EnumSet.noneOf(PostType.class);
    static {
        RULES.put(ANY, r -> true);
        RULES.put(RANGED, r -> r instanceof IRangedRecruit);
        RULES.put(MELEE, r -> !(r instanceof IRangedRecruit));
        RULES.put(BOWMAN, r -> r instanceof BowmanEntity);
        RULES.put(CROSSBOWMAN, r -> r instanceof CrossBowmanEntity);
        RULES.put(SHIELDMAN, r -> r instanceof RecruitShieldmanEntity);
        RULES.put(RECRUIT, r -> r instanceof RecruitEntity);
    }
    public boolean accepts(AbstractRecruitEntity recruit) {
        Predicate<AbstractRecruitEntity> rule;
        synchronized (RULES) { rule = RULES.get(this); }
        try { return rule.test(Objects.requireNonNull(recruit, "recruit")); }
        catch (RuntimeException integrationFailure) {
            synchronized (RULES) {
                if (WARNED_RULES.add(this))
                    GarrisonSecurity.dataWarning("Post compatibility rule {} failed and will reject the recruit: {}", this, integrationFailure.getMessage());
            }
            return false;
        }
    }
    /** Register expanded compatibility from common setup, before gameplay. */
    public static void register(PostType type, Predicate<AbstractRecruitEntity> rule) {
        synchronized (RULES) {
            PostType checked = Objects.requireNonNull(type, "type");
            RULES.put(checked, Objects.requireNonNull(rule, "rule")); WARNED_RULES.remove(checked);
        }
    }
    public int specificity() { return this == ANY ? 2 : this == RANGED || this == MELEE ? 1 : 0; }
}
