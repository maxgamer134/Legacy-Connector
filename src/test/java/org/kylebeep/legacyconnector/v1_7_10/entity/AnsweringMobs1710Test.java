package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Answering1710;

/** Answers of 1.7.10's mobs, chunks and scoreboard, read from their bytecode. */
class AnsweringMobs1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** {@code EntityLivingBase.onDeathUpdate} hands over {@code attackingPlayer}. */
    @Test
    void itsExperienceKnowsTheKiller() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(Answering1710.Own.class);
        assertEquals(0, mob.mcc$experience());
        HostedMob1710.host(mob).lastHurtByPlayer = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData(), GameType.SURVIVAL);
        assertEquals(7, mob.mcc$experience());
    }

    /** {@code Chunk.isEmpty} answers false; only {@code EmptyChunk} says otherwise. */
    @Test
    void aChunkAModMadeIsNotEmpty() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        assertFalse(new Chunk(World.mcc$wrap(level), 0, 0).isEmpty());
    }
}
