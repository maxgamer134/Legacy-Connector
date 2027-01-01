package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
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
class FreshLists1122Test {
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
        Allocated.set(level.getServer(), MinecraftServer.class, "playerList", Allocated.of(net.minecraft.server.dedicated.DedicatedPlayerList.class));
        world = WorldBridge1122.wrap(level);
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
        var chunk = Chunk.mcc$of(world, LandForTests.empty(0, 0));
        assertEquals(3, chunk.getEntityLists()[4].size());
        for (int turn = 0; !chunk.getEntityLists()[4].isEmpty(); turn++) {
            assertTrue(turn < 10, "the list is never empty");
            chunk.removeEntity(chunk.getEntityLists()[4].iterator().next());
        }
        nextTick();
        assertEquals(3, chunk.getEntityLists()[4].size(), "the game still has them");
        for (int turn = 0; !chunk.getEntityLists()[4].isEmpty(); turn++) {
            assertTrue(turn < 10, "the list is never empty");
            chunk.getEntityLists()[4].remove(chunk.getEntityLists()[4].iterator().next());
        }
        nextTick();
        Entity first = chunk.getEntityLists()[4].iterator().next();
        chunk.removeEntityAtIndex(first, 9);
        assertEquals(3, chunk.getEntityLists()[4].size(), "it was not in that one");
        chunk.removeEntityAtIndex(first, 4);
        assertEquals(2, chunk.getEntityLists()[4].size());
    }

    @Test
    void theLoadedChunks() throws Exception {
        var land = List.of(Chunk.mcc$of(world, LandForTests.empty(0, 0)), Chunk.mcc$of(world, LandForTests.empty(-1, 2)));
        var storage = (IChunkLoader) Proxy.newProxyInstance(IChunkLoader.class.getClassLoader(), new Class<?>[] {IChunkLoader.class}, (p, m, args) -> null);
        var provider = new ChunkProviderServer((WorldServer) world, storage, null) {
            @Override
            public Collection<Chunk> getLoadedChunks() {
                return land;
            }

            @Override
            public Chunk getLoadedChunk(int x, int z) {
                return land.stream().filter(c -> c.x == x && c.z == z).findFirst().orElse(null);
            }
        };
        assertEquals(2, ChunkProviderServer.mcc$get$loadedChunks(provider).size());
        for (int turn = 0; !ChunkProviderServer.mcc$get$loadedChunks(provider).isEmpty(); turn++) {
            assertTrue(turn < 10, "the list is never empty");
            var chunks = ChunkProviderServer.mcc$get$loadedChunks(provider);
            long key = chunks.keySet().iterator().nextLong();
            assertTrue(chunks.remove(key) != null && chunks.get(key) == null);
        }
        nextTick();
        var chunks = ChunkProviderServer.mcc$get$loadedChunks(provider);
        assertEquals(2, chunks.size(), "the game still has them");
        for (var i = chunks.values().iterator(); i.hasNext();) {
            i.next();
            i.remove();
        }
        assertTrue(ChunkProviderServer.mcc$get$loadedChunks(provider).isEmpty());
        nextTick();
        chunks.clear();
        assertTrue(chunks.isEmpty());
    }

    @Test
    void theActiveChunksAreOneSetForTheTick() throws Exception {
        var own = new legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos(7, 7);
        World.mcc$get$activeChunkSet(world).add(own);
        assertTrue(World.mcc$get$activeChunkSet(world).contains(own));
        nextTick();
        assertTrue(World.mcc$get$activeChunkSet(world).isEmpty());
    }
}
