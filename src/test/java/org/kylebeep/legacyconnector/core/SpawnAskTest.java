package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import net.minecraft.world.entity.MobSpawnType;
import org.junit.jupiter.api.Test;

/** A mod's spawn rule is asked for the spawns the old game had, not when a mob is put down, summoned or bred (Carry On asks with type EVENT). */
class SpawnAskTest {
    @Test
    void onlyTheSpawnersOfTheOldGameAsk() {
        var asked = EnumSet.noneOf(MobSpawnType.class);
        for (MobSpawnType type : MobSpawnType.values()) if (SpawnAsk.due(type)) asked.add(type);
        assertEquals(EnumSet.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION, MobSpawnType.SPAWNER, MobSpawnType.TRIAL_SPAWNER), asked);
    }

    /** doSpecialSpawn's callers: 1.7.10 SpawnerAnimals.findChunksForSpawning; 1.12.2 WorldEntitySpawner, MobSpawnerBaseLogic and ItemMonsterPlacer. */
    @Test
    void aMobsSetUpIsAnnouncedWhereTheOldGameDid() {
        var old = EnumSet.noneOf(MobSpawnType.class);
        var later = EnumSet.noneOf(MobSpawnType.class);
        for (MobSpawnType type : MobSpawnType.values()) {
            if (SpawnAsk.special1710(type)) old.add(type);
            if (SpawnAsk.special1122(type)) later.add(type);
        }
        assertEquals(EnumSet.of(MobSpawnType.NATURAL), old);
        assertEquals(EnumSet.of(MobSpawnType.NATURAL, MobSpawnType.SPAWNER, MobSpawnType.TRIAL_SPAWNER, MobSpawnType.SPAWN_EGG, MobSpawnType.DISPENSER), later);
    }
}
