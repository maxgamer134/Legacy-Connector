package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Mob;

/**
 * When Forge 1.7.10 to 1.12.2 posted {@code LivingSpawnEvent.AllowDespawn}: {@code EntityLiving.despawnEntity} asked for a mob that is not kept, and only when
 * {@code (idle time & 31) == 31}. A player within 32 blocks sets that time back every tick, so it was never posted for a mob near one. NeoForge posts its
 * {@code MobDespawnEvent} for every mob in every tick; listeners of the parent event (Nuclear Tech Mod's, which gives mobs their gear) took each for a spawn.
 */
public final class DespawnAsk {
    private DespawnAsk() {}

    /** The old game counted the idle time up in the same tick before it asked, today's asks first: 30 here is the 31 there. */
    public static boolean due(Mob mob) {
        return (mob.getNoActionTime() + 1 & 31) == 31 && !mob.isPersistenceRequired();
    }
}
