package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** Air written over air changes nothing and answers false, except where something still hangs on the place. */
class AirOverAirTest {
    private static final BlockPos AIR = new BlockPos(3, 70, 5), STONE = new BlockPos(4, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private BlocksLevel level;

    @BeforeEach
    void aWorld() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of(STONE, Blocks.STONE.defaultBlockState(), AIR.above(), Blocks.CAVE_AIR.defaultBlockState()))
                .withWorldData().withServer().writable();
        Allocated.set(level.getServer(), MinecraftServer.class, "running", true);
    }

    private LevelChunk chunk() {
        return level.getChunkSource().getChunkNow(0, 0);
    }

    /** Through the 1.7.10 world, whatever the flags ask for; air with a metadata goes the usual way, which changes nothing here. */
    @Test
    void the1710WriteAnswersFalseWithEveryFlag() {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var air = legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        for (int flags = 0; flags <= 3; flags++) assertFalse(world.setBlock(3, 70, 5, air, 0, flags), "flags " + flags);
        assertFalse(world.setBlock(3, 70, 5, air, 5, 3));
        DeferredGenWrites.block(level, AIR, Blocks.STONE.defaultBlockState());
        assertTrue(world.setBlock(3, 70, 5, air, 0, 3));
        assertNull(DeferredGenWrites.pendingState(level, AIR));
    }

    @Test
    void airOverAirAnswersFalseAndAnythingElseGoesItsWay() {
        assertEquals(Boolean.FALSE, AirOverAir.answer(level, AIR));
        assertEquals(Boolean.FALSE, AirOverAir.answer(level, AIR.above()), "cave air was air to an old mod");
        assertNull(AirOverAir.answer(level, STONE));
        assertNull(AirOverAir.answer(level, new BlockPos(3, 5000, 5)));
    }

    @Test
    void aSnapshotBeingCapturedGetsNothing() {
        level.captureBlockSnapshots = true;
        assertEquals(Boolean.FALSE, AirOverAir.answer(level, AIR));
        assertEquals(0, level.capturedBlockSnapshots.size());
    }

    @Test
    void aBlockEntityOrItsNoteAtThePlaceGoesTheUsualWay() {
        chunk().getBlockEntities().put(AIR, new ChestBlockEntity(AIR, Blocks.CHEST.defaultBlockState()));
        assertNull(AirOverAir.answer(level, AIR));
        chunk().getBlockEntities().clear();
        var note = new CompoundTag();
        note.putString("id", "DUMMY");
        chunk().setBlockEntityNbt(noteAt(note, AIR));
        assertNull(AirOverAir.answer(level, AIR));
    }

    private static CompoundTag noteAt(CompoundTag note, BlockPos pos) {
        note.putInt("x", pos.getX());
        note.putInt("y", pos.getY());
        note.putInt("z", pos.getZ());
        return note;
    }

    @Test
    void aBlockThatStillWaitsForThePlaceIsTakenAway() {
        DeferredGenWrites.block(level, AIR, Blocks.STONE.defaultBlockState());
        assertEquals(Boolean.TRUE, AirOverAir.answer(level, AIR), "the old game had the block there already");
        assertNull(DeferredGenWrites.pendingState(level, AIR));
        assertEquals(Boolean.FALSE, AirOverAir.answer(level, AIR));
    }
}
