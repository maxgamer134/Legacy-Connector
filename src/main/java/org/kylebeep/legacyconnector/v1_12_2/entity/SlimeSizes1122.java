package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySlime;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.world.entity.Entity;

/**
 * The size of a 1.12.2 mod's slime where the game asks a slime's. {@code EntitySlime} and {@code EntityMagmaCube} name the game's own loot tables for the sizes
 * that drop something; those tables ask the size once more in 1.21.1, of the game's {@code Slime} class only, so a mod's slimes and magma cubes with the
 * inherited table dropped nothing.
 */
public final class SlimeSizes1122 {
    private SlimeSizes1122() {}

    public static boolean matches(MinMaxBounds.Ints wanted, Entity entity) {
        return entity instanceof MobHost1122 host && host.mcc$legacy() instanceof EntitySlime slime && wanted.matches(slime.getSlimeSize());
    }
}
