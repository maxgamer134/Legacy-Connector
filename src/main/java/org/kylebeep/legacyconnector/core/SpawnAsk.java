package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.EntitySpawnReason;

/**
 * When Forge 1.7.10 to 1.12.2 posted {@code LivingSpawnEvent.CheckSpawn} and the game asked a block whether a mob may spawn on it: the natural spawner, the
 * animals of a new chunk and a mob spawner's block. NeoForge's {@code MobSpawnEvent.PositionCheck} is also posted by mods that only want to know whether a mob
 * may stand somewhere (Carry On, type {@code EVENT}, before it puts a carried mob down) and for summoned mobs: a mod's spawn rule (its mob cap, the light, its
 * dimensions) answered those with a refusal.
 */
public final class SpawnAsk {
    private SpawnAsk() {}

    public static boolean due(EntitySpawnReason type) {
        return type == EntitySpawnReason.NATURAL || type == EntitySpawnReason.CHUNK_GENERATION || type == EntitySpawnReason.SPAWNER || type == EntitySpawnReason.TRIAL_SPAWNER;
    }
}
