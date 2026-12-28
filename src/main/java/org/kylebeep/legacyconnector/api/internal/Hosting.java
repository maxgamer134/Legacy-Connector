package org.kylebeep.legacyconnector.api.internal;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.api.LegacyDimension;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BreakingTool;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BuildHeight;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/** Implementation of the API 0.5 entity, world, effect and item helpers ({@code LegacyEntities}, {@code LegacyEffects}, ...). */
public final class Hosting {
    private Hosting() {}

    private static boolean shim1710(LegacyVersion version) {
        return switch (version) {
            case V1_7_10, V1_7_2, V1_4_7, V1_5_2, V1_6_4, V1_2_5, V1_3_2, V1_1, V1_0 -> true;
            default -> false;
        };
    }

    public static Object entityToLegacy(Entity modern, LegacyVersion version, boolean create) {
        if (modern == null) return null;
        return switch (version) {
            case V1_7_10, V1_7_2, V1_4_7, V1_5_2, V1_6_4, V1_2_5, V1_3_2, V1_1, V1_0 -> create ? EntityBridge.wrap(modern) : EntityBridge.knownView(modern);
            case V1_12_2, V1_11_2, V1_10_2, V1_9_4, V1_8_9 -> create ? EntityBridge1122.wrap(modern) : EntityBridge1122.existing(modern);
            case VB1_7_3 -> create ? org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173.wrap(modern) : null;
            case V1_20_1 -> modern;
        };
    }

    public static java.util.List<LegacyDimension> dimensions(LegacyVersion version) {
        java.util.List<LegacyDimension> out = new java.util.ArrayList<>();
        if (shim1710(version)) {
            for (var e : legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$modDimensions().entrySet()) {
                out.add(new LegacyDimension(org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.id(e.getKey()), e.getKey(), e.getValue().getName()));
            }
        } else if (version.family() == LegacyVersion.V1_12_2) {
            for (var e : org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.modDimensions().entrySet()) {
                out.add(new LegacyDimension(org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.id(e.getKey()), e.getKey(),
                        e.getValue().mcc$providerClass().getName()));
            }
        }
        return java.util.List.copyOf(out);
    }

    public static Entity entityFromLegacy(Object legacy) {
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e) return e.mcc$entity;
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity e) return e.mcc$entity;
        if (legacy instanceof legacyconnector.vb1_7_3.net.minecraft.entity.Entity e) return e.mcc$modern;
        if (legacy instanceof Entity e) return e;
        return null;
    }

    public static Level levelFromLegacy(Object world) {
        if (world instanceof legacyconnector.v1_7_10.net.minecraft.world.World w) return w.mcc$levelObject();
        if (world instanceof legacyconnector.v1_12_2.net.minecraft.world.World w) return w.mcc$levelObject();
        if (world instanceof legacyconnector.vb1_7_3.net.minecraft.world.World w) return w.mcc$level();
        if (world instanceof Level level) return level;
        if (world instanceof net.minecraft.world.level.WorldGenLevel region) return region.getLevel();
        return null;
    }

    public static Object aiTask(Object living, int mutexBits,
            java.util.function.Function<net.minecraft.world.entity.PathfinderMob, net.minecraft.world.entity.ai.goal.Goal> goal) {
        java.util.Objects.requireNonNull(goal, "goal");
        if (living instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving l) {
            return new legacyconnector.v1_7_10.net.minecraft.entity.ai.GoalTask(l, mutexBits, goal) {};
        }
        if (living instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving l) {
            return new legacyconnector.v1_12_2.net.minecraft.entity.ai.GoalTask1122(l, mutexBits,
                    m -> m instanceof net.minecraft.world.entity.PathfinderMob p ? goal.apply(p) : null) {};
        }
        throw new IllegalArgumentException("not a legacy EntityLiving with AI tasks: " + (living == null ? "null" : living.getClass().getName()));
    }

    public static int bottomY(Object world) {
        if (world instanceof legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess access) return BuildHeight.bottom(access);
        if (world instanceof Level level) return level.getMinY();
        return 0;
    }

    public static int topY(Object world) {
        if (world instanceof legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess access) return BuildHeight.top(access);
        if (world instanceof Level level) return (level.getMaxY() + 1);
        return 256;
    }

    public static ParticleOptions particle(String name, LegacyVersion version, double vx, double vy, double vz) {
        return name == null || !shim1710(version) ? null : SoundBridge.particle(name, vx, vy, vz);
    }

    public static Vec3 shownPosition(Level level, Vec3 point) {
        return level == null || point == null || !org.kylebeep.legacyconnector.core.WorldPositions.active() ? point
                : org.kylebeep.legacyconnector.core.WorldPositions.project(level, point);
    }

    public static Holder<MobEffect> effect(int id, LegacyVersion version) {
        return shim1710(version) ? PotionBridge.effectOrNull(id) : null;
    }

    public static ItemStack breakingTool(Player player) {
        return BreakingTool.of(player);
    }

    public static double attackSpeed(Object legacyItem) {
        return legacyItem instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item ? ItemBridge.legacyAttackSpeed(item) : Double.NaN;
    }
}
