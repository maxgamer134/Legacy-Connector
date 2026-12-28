package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Forge's {@code Block.isBurning}: up to 1.12.2 every entity standing in fire, lava or a block answering true took one point of fire damage and caught
 * fire ({@code World.func_147470_e} / {@code isFlammableWithin}, asked by {@code Entity.moveEntity}). The modern entity knows fire and lava by themselves
 * only, so a hosted block that burns does it to the entities inside it.
 */
public final class BurningBlocks {
    private BurningBlocks() {}

    /** The entity is inside a burning block this tick. */
    public static void touch(Entity entity) {
        touch(entity, () -> entity.hurtOrSimulate(entity.damageSources().inFire(), 1.0F));
    }

    /** The same with the version's own way to hurt it; {@code burn} says whether the hit landed. */
    public static void touch(Entity entity, java.util.function.BooleanSupplier burn) {
        if (entity.level().isClientSide() || entity.fireImmune()) return;
        boolean hurt = burn.getAsBoolean();
        // a player caught fire after a second only (its fire counter starts at -20), which is about when the second hit lands
        if (entity.getRemainingFireTicks() <= 0 && !entity.isInWaterOrRain() && ignites(entity instanceof Player, hurt, entity.tickCount)) entity.igniteForSeconds(8.0F);
    }

    static boolean ignites(boolean player, boolean hurt, int tick) {
        return !player || hurt && tick >= 20;
    }
}
