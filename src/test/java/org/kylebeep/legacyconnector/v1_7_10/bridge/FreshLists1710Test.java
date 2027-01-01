package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.LandForTests;

/** Lists the old game kept: a loop that takes out of one until it is empty ends, and the next tick shows what the game has. */
@Timeout(20)
class FreshLists1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        world = World.mcc$wrap(level);
    }

    private void nextTick() throws ReflectiveOperationException {
        Allocated.set(level.getServer(), MinecraftServer.class, "tickCount", level.getServer().getTickCount() + 1);
    }

    private void pigs(int count) {
        for (int i = 0; i < count; i++) {
            var pig = EntityType.PIG.create(level);
            pig.setId(900 + i);
            pig.setPos(3.5D + i, 70.0D, 3.5D);
            level.entities.add(pig);
        }
    }

    @Test
    void aChunksEntities() throws Exception {
        pigs(3);
        var chunk = new Chunk(world, LandForTests.empty(0, 0));
        assertEquals(3, Chunk.mcc$get$entityLists(chunk)[4].size());
        for (int turn = 0; !Chunk.mcc$get$entityLists(chunk)[4].isEmpty(); turn++) {
            assertTrue(turn < 10, "the list is never empty");
            chunk.removeEntity((Entity) Chunk.mcc$get$entityLists(chunk)[4].get(0));
        }
        nextTick();
        assertEquals(3, Chunk.mcc$get$entityLists(chunk)[4].size(), "the game still has them");
        for (int turn = 0; !Chunk.mcc$get$entityLists(chunk)[4].isEmpty(); turn++) {
            assertTrue(turn < 10, "the list is never empty");
            Chunk.mcc$get$entityLists(chunk)[4].remove(0);
        }
        nextTick();
        var first = (Entity) Chunk.mcc$get$entityLists(chunk)[4].get(0);
        chunk.removeEntityAtIndex(first, 9);
        assertEquals(3, Chunk.mcc$get$entityLists(chunk)[4].size(), "it was not in that one");
        chunk.removeEntityAtIndex(first, 4);
        assertEquals(2, Chunk.mcc$get$entityLists(chunk)[4].size());
    }

    @Test
    void theActiveChunksAreOneSetForTheTick() throws Exception {
        var set = World.mcc$get$activeChunkSet(world);
        set.add("a mod's");
        assertTrue(World.mcc$get$activeChunkSet(world).contains("a mod's"));
        nextTick();
        assertTrue(World.mcc$get$activeChunkSet(world).isEmpty());
    }
}
