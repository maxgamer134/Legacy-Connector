package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.entity.ai.util.AirRandomPos;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.HoverRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

/**
 * Forward stage A1, mob AI API that 1.17 split or reshaped ({@code forward/1.16.5/mc-calls.tsv}, batch "wide rows"): {@code RandomPos} (1.17:
 * {@code DefaultRandomPos}, {@code LandRandomPos}, {@code AirRandomPos}, {@code HoverRandomPos}), the 1.16 {@code EntityPredicate} switches and
 * {@code GlobalEntityTypeAttributes.put}.
 */
public final class Mobs1165 {
    private Mobs1165() {
    }

    public static Vec3 getPos(PathfinderMob mob, int horizontal, int vertical) {
        return DefaultRandomPos.getPos(mob, horizontal, vertical);
    }

    public static Vec3 getLandPos(PathfinderMob mob, int horizontal, int vertical) {
        return LandRandomPos.getPos(mob, horizontal, vertical);
    }

    public static Vec3 getPosAvoid(PathfinderMob mob, int horizontal, int vertical, Vec3 avoid) {
        return DefaultRandomPos.getPosAway(mob, horizontal, vertical, avoid);
    }

    public static Vec3 getLandPosAvoid(PathfinderMob mob, int horizontal, int vertical, Vec3 avoid) {
        return LandRandomPos.getPosAway(mob, horizontal, vertical, avoid);
    }

    /** 1.16's {@code getPosTowards} without an angle searched a quarter turn to each side. */
    public static Vec3 getPosTowards(PathfinderMob mob, int horizontal, int vertical, Vec3 target) {
        return DefaultRandomPos.getPosTowards(mob, horizontal, vertical, target, Math.PI / 2);
    }

    public static Vec3 getPosTowards(PathfinderMob mob, int horizontal, int vertical, Vec3 target, double angle) {
        return DefaultRandomPos.getPosTowards(mob, horizontal, vertical, target, angle);
    }

    public static Vec3 getLandPosTowards(PathfinderMob mob, int horizontal, int vertical, Vec3 target) {
        return LandRandomPos.getPosTowards(mob, horizontal, vertical, target);
    }

    /** 1.16's {@code getAirPos} searched along a direction (bees): 1.17's air-and-water search takes the direction's x and z. */
    public static Vec3 getAirPos(PathfinderMob mob, int horizontal, int vertical, int yOffset, Vec3 direction, double angle) {
        return AirAndWaterRandomPos.getPos(mob, horizontal, vertical, yOffset, direction.x, direction.z, angle);
    }

    public static Vec3 getAirPosTowards(PathfinderMob mob, int horizontal, int vertical, int yOffset, Vec3 target, double angle) {
        return AirRandomPos.getPosTowards(mob, horizontal, vertical, yOffset, target, angle);
    }

    public static Vec3 getLandPos(PathfinderMob mob, int horizontal, int vertical, java.util.function.ToDoubleFunction<net.minecraft.core.BlockPos> weight) {
        return LandRandomPos.getPos(mob, horizontal, vertical, weight);
    }

    public static Vec3 getAboveLandPos(PathfinderMob mob, int horizontal, int vertical, Vec3 direction, float angle, int maxAbove, int minAbove) {
        return HoverRandomPos.getPos(mob, horizontal, vertical, direction.x, direction.z, angle, maxAbove, minAbove);
    }

    /**
     * {@code allowInvulnerable()}, {@code allowSameTeam()}, {@code allowNonAttackable()} of 1.16's {@code EntityPredicate}: 1.17 kept only the
     * combat flag that covers all three, so any of them gives non-combat conditions with the same range, sight and selector.
     */
    public static TargetingConditions nonCombat(TargetingConditions conditions) {
        TargetingConditions out = TargetingConditions.forNonCombat();
        try {
            out.range((Double) field("range").get(conditions));
            if (!(Boolean) field("checkLineOfSight").get(conditions)) out.ignoreLineOfSight();
            if (!(Boolean) field("testInvisible").get(conditions)) out.ignoreInvisibilityTesting();
            @SuppressWarnings("unchecked")
            Predicate<LivingEntity> selector = (Predicate<LivingEntity>) field("selector").get(conditions);
            if (selector != null) out.selector(selector);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("TargetingConditions layout", e);
        }
        return out;
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = TargetingConditions.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Map<EntityType<?>, AttributeSupplier> forgeAttributes;

    /**
     * {@code DefaultAttributes.put(type, attributes)} (Forge 36 {@code GlobalEntityTypeAttributes.put}): the attributes NeoForge gives the type
     * (the map its attribute creation event fills); answers the attributes the type had before, as a map's put does.
     */
    @SuppressWarnings("unchecked")
    public static synchronized AttributeSupplier putAttributes(EntityType<? extends LivingEntity> type, AttributeSupplier attributes) {
        try {
            if (forgeAttributes == null) {
                Field f = net.neoforged.neoforge.common.CommonHooks.class.getDeclaredField("FORGE_ATTRIBUTES");
                f.setAccessible(true);
                forgeAttributes = (Map<EntityType<?>, AttributeSupplier>) f.get(null);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NeoForge attribute map", e);
        }
        return forgeAttributes.put(type, attributes);
    }
}
