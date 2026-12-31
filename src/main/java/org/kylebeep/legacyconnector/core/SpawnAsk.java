package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.MobSpawnType;

/**
 * When Forge 1.7.10 to 1.12.2 posted {@code LivingSpawnEvent.CheckSpawn} and the game asked a block whether a mob may spawn on it: the natural spawner, the
 * animals of a new chunk and a mob spawner's block. NeoForge's {@code MobSpawnEvent.PositionCheck} is also posted by mods that only want to know whether a mob
 * may stand somewhere (Carry On, type {@code EVENT}, before it puts a carried mob down) and for summoned mobs: a mod's spawn rule (its mob cap, the light, its
 * dimensions) answered those with a refusal.
 */
public final class SpawnAsk {
    private SpawnAsk() {}

    public static boolean due(MobSpawnType type) {
        return type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION || type == MobSpawnType.SPAWNER || type == MobSpawnType.TRIAL_SPAWNER;
    }

    /**
     * When Forge 1.7.10 and older posted {@code LivingSpawnEvent.SpecialSpawn}: the natural spawner alone ({@code SpawnerAnimals}), not a mob spawner's block, an egg or the
     * animals of a new chunk. NeoForge's {@code FinalizeSpawnEvent} comes for every mob that is set up: summoned, bred, from a structure.
     */
    public static boolean special1710(MobSpawnType type) {
        return type == MobSpawnType.NATURAL;
    }

    /** The same for Forge 1.12.2: the natural spawner, a mob spawner's block and a spawn egg, also from a dispenser. */
    public static boolean special1122(MobSpawnType type) {
        return type == MobSpawnType.NATURAL || type == MobSpawnType.SPAWNER || type == MobSpawnType.TRIAL_SPAWNER || type == MobSpawnType.SPAWN_EGG
                || type == MobSpawnType.DISPENSER;
    }
}
