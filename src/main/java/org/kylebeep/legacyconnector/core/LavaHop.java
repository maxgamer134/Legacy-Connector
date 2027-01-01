package org.kylebeep.legacyconnector.core;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * How lava threw up a dropped item up to 1.12.2 ({@code EntityItem.onUpdate}): when the item came into another cell and at every 25th tick, moving or not. The
 * modern item floats in lava and leaves out three of four moves while it lies still. Runs after the item's tick, for a mod's lava only.
 */
public final class LavaHop {
    private LavaHop() {}

    /** Whether the item looked for lava in this tick; its old position was {@code up} above its feet. */
    public static boolean looks(ItemEntity item, double up) {
        return (int) item.xo != (int) item.getX() || (int) (item.yo + up) != (int) (item.getY() + up) || (int) item.zo != (int) item.getZ() || item.tickCount % 25 == 0;
    }

    /** The throw with the drag that followed it in the same tick. On the ground the old item turned the throw round ({@code motionY *= -0.5}): it slid only. */
    public static void hop(ItemEntity item) {
        var random = item.getRandom();
        float drag = 0.98F;
        if (item.onGround()) {
            var below = item.getBlockPosBelowThatAffectsMyMovement();
            drag *= item.level().getBlockState(below).getFriction(item.level(), below, item);
        }
        double x = (random.nextFloat() - random.nextFloat()) * 0.2F, z = (random.nextFloat() - random.nextFloat()) * 0.2F;
        item.setDeltaMovement(x * drag, item.onGround() ? 0.0D : 0.20000000298023224D * 0.9800000190734863D, z * drag);
        item.hasImpulse = true;
        fizz(item);
    }

    /** The sound of the throw. */
    public static void fizz(Entity entity) {
        entity.playSound(SoundEvents.GENERIC_BURN, 0.4F, 2.0F + entity.getRandom().nextFloat() * 0.4F);
    }
}
