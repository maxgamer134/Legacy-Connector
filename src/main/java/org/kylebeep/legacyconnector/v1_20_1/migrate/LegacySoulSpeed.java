package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * 1.20.1's soul speed methods on an entity that overrides them. 1.20.1 hard-wired soul speed into {@code LivingEntity}: on every block change (and on
 * landing) {@code if (shouldRemoveSoulSpeed(stateBelow)) removeSoulSpeed(); tryAddSoulSpeed();}, and each tick {@code if (canSpawnSoulSpeedParticle())
 * spawnSoulSpeedParticle()}; an entity class could replace any of them (an empty override keeps its mobs from the boost). 1.21.1 runs the same through the
 * soul speed enchantment's location-changed effects (boost, wear) and tick effects (particles, sound). For an entity with such overrides the enchantment's
 * own location effects are left out (EnchantmentLegacySoulSpeed1201Mixin) and the block change calls the entity's methods in the 1.20.1 order
 * (LivingEntityLegacySoulSpeed1201Mixin); the ones it does not override are the enchantment's effects ({@link #addNative}, {@link #removeNative}), as
 * is a super call of an override (mc-calls rows, Members1201Compat). Its tick effects run while {@code canSpawnSoulSpeedParticle()} answers true.
 * APPROXIMATION: that answer gates the enchantment's tick effects, which keep their own conditions (moving, on a soul speed block).
 */
public final class LegacySoulSpeed {
    /** Set while the layer runs the enchantment's own soul speed effects for an entity with overrides. */
    private static final ThreadLocal<Boolean> NATIVE = new ThreadLocal<>();

    private LegacySoulSpeed() {}

    /** Whether the entity's class replaces 1.20.1's soul speed boost (either half of it). */
    public static boolean overridden(Entity entity) {
        return entity instanceof LegacySoulSpeedAdd || entity instanceof LegacySoulSpeedRemove;
    }

    /** Whether the enchantment is the vanilla soul speed one, the one 1.20.1's methods stood for. */
    public static boolean isSoulSpeed(Enchantment enchantment, ServerLevel level) {
        return level.registryAccess().lookup(Registries.ENCHANTMENT).map(r -> r.getValue(Enchantments.SOUL_SPEED) == enchantment).orElse(false);
    }

    /** Whether the enchantment's location effects are skipped for this entity: its class's methods stand for them. */
    public static boolean skipLocationEffects(Enchantment enchantment, ServerLevel level, LivingEntity entity) {
        return overridden(entity) && NATIVE.get() == null && isSoulSpeed(enchantment, level);
    }

    /** Whether the enchantment's tick effects are skipped for this entity this tick: its {@code canSpawnSoulSpeedParticle()} said no. */
    public static boolean skipTickEffects(Enchantment enchantment, ServerLevel level, Entity entity) {
        return entity instanceof LegacySoulSpeedParticles particles && NATIVE.get() == null && isSoulSpeed(enchantment, level)
                && !particles.canSpawnSoulSpeedParticle();
    }

    /** 1.20.1's block change part: {@code if (shouldRemoveSoulSpeed(stateBelow)) removeSoulSpeed(); tryAddSoulSpeed();}. */
    public static void changedBlock(LivingEntity entity) {
        if (!overridden(entity)) return;
        BlockPos below = entity.getOnPosLegacy();
        if (Members1201Compat.shouldRemoveSoulSpeed(entity, entity.level().getBlockState(below))) {
            if (entity instanceof LegacySoulSpeedRemove remove) remove.removeSoulSpeed();
            else removeNative(entity);
        }
        if (entity instanceof LegacySoulSpeedAdd add) add.tryAddSoulSpeed();
        else addNative(entity);
    }

    /** 1.20.1's own {@code tryAddSoulSpeed()} for an entity with overrides: the soul speed enchantment's location effects alone. */
    public static void addNative(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        Boolean was = NATIVE.get();
        NATIVE.set(Boolean.TRUE);
        try {
            EnchantmentHelper.runIterationOnEquipment(entity, (holder, lvl, item) -> {
                if (holder.is(Enchantments.SOUL_SPEED)) holder.value().runLocationChangedEffects(level, lvl, item, entity);
            });
        } finally {
            if (was == null) NATIVE.remove();
        }
    }

    /** 1.20.1's own {@code removeSoulSpeed()} for an entity with overrides: ends the soul speed enchantment's active location effects. */
    public static void removeNative(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel)) return;
        EnchantmentHelper.runIterationOnEquipment(entity, (holder, lvl, item) -> {
            if (holder.is(Enchantments.SOUL_SPEED)) holder.value().stopLocationBasedEffects(lvl, item, entity);
        });
    }
}
