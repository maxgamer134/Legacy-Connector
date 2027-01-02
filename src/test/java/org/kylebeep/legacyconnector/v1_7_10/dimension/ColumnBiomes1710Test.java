package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.OldLand;
import org.kylebeep.legacyconnector.core.worldgen.RegionRef;
import testmod1710.Border1710;

/** 1.7.10 kept a biome for each of a chunk's 256 columns; the modern chunk has one for 4x4. A mod's chunk manager is asked for the column, not for the cell. */
class ColumnBiomes1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A loaded chunk with the biomes its level's source gave it, and what was written over them since. */
    static class Loaded extends LevelChunk {
        LegacyBiomeSource source;
        Map<Integer, Holder<Biome>> written;

        Loaded() {
            super(null, (ChunkPos) null);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            var over = written.get((z & 3) << 2 | (x & 3));
            return over != null ? over : source.getNoiseBiome(x, y, z, null);
        }

        /** Made without its constructor, which fills them in; a chunk of the game always has the array. */
        @Override
        public net.minecraft.world.level.chunk.LevelChunkSection[] getSections() {
            return new net.minecraft.world.level.chunk.LevelChunkSection[0];
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return 63;
        }
    }

    private static LegacyBiomeSource source(WorldChunkManager manager) throws Exception {
        var lookup = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        var source = new LegacyBiomeSource(7, HolderSet.direct(lookup.listElements().toList()));
        Allocated.set(source, LegacyBiomeSource.class, "manager", manager);
        return source;
    }

    private static Loaded chunk(LegacyBiomeSource source) throws Exception {
        Loaded chunk = Allocated.of(Loaded.class);
        chunk.source = source;
        chunk.written = new HashMap<>();
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        return chunk;
    }

    /** The world of a level whose chunk 0,0 is {@code chunk} (none: null), asked on the server's thread. */
    private static World world(LegacyBiomeSource source, WorldChunkManager manager, LevelChunk chunk) throws Exception {
        ServerLevel level = Allocated.withGenerator(new LegacyChunkGenerator(7, source, ""));
        var server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "serverThread", Thread.currentThread());
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, Level.class, "profiler", (java.util.function.Supplier<?>) () -> InactiveProfiler.INSTANCE);
        var chunks = level.getChunkSource();
        Allocated.set(chunks, ServerChunkCache.class, "level", level);
        Allocated.set(chunks, ServerChunkCache.class, "mainThread", Thread.currentThread());
        long[] positions = new long[4];
        Arrays.fill(positions, ChunkPos.asLong(0, 0));
        Allocated.set(chunks, ServerChunkCache.class, "lastChunkPos", positions);
        ChunkStatus[] statuses = new ChunkStatus[4];
        Arrays.fill(statuses, ChunkStatus.FULL);
        Allocated.set(chunks, ServerChunkCache.class, "lastChunkStatus", statuses);
        ChunkAccess[] last = new ChunkAccess[4];
        Arrays.fill(last, chunk);
        Allocated.set(chunks, ServerChunkCache.class, "lastChunk", last);
        WorldServer world = Allocated.of(WorldServer.class);
        Allocated.set(world, World.class, "mcc$level", new RegionRef(level));
        WorldProvider provider = new WorldProviderSurface();
        provider.worldChunkMgr = manager;
        Allocated.set(world, World.class, "mcc$provider", provider);
        return world;
    }

    @Test
    void theServerThreadGetsTheBiomeOfTheColumn() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null); // the chunk was generated: its cells are known
        var world = world(source, manager, chunk(source));
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                assertSame(x < 5 ? BiomeGenBase.desert : BiomeGenBase.plains, world.getBiomeGenForCoords(x, z), x + "," + z);
                assertSame(world.getBiomeGenForCoords(x, z), world.getBiomeGenForCoordsBody(x, z));
            }
        }
    }

    @Test
    void theChunksArrayHasAllOfThem() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        var loaded = chunk(source);
        var world = world(source, manager, loaded);
        var chunk = new Chunk(world, loaded);
        byte[] ids = chunk.getBiomeArray();
        for (int i = 0; i < 256; i++) assertEquals((i & 15) < 5 ? BiomeGenBase.desert.biomeID : BiomeGenBase.plains.biomeID, ids[i] & 255, "column " + i);
        assertSame(BiomeGenBase.desert, chunk.getBiomeGenForWorldCoords(4, 9, manager));
        assertSame(BiomeGenBase.plains, chunk.getBiomeGenForWorldCoords(5, 9, manager));
    }

    @Test
    void aBiomeWrittenIntoTheChunkStands() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        var loaded = chunk(source);
        var world = world(source, manager, loaded);
        assertSame(BiomeGenBase.plains, world.getBiomeGenForCoords(6, 1));
        loaded.written.put(1, VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.JUNGLE)); // x 4 to 7, z 0 to 3
        for (int x = 4; x < 8; x++) assertSame(BiomeGenBase.jungle, world.getBiomeGenForCoords(x, 1), "column " + x);
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(4, 4), "the cell beside it");
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(3, 1));
    }

    /** The land an old mod shapes must not depend on whether the chunk is loaded: then the manager's answer holds, as for a worker. */
    @Test
    void shapedLandDoesNotLookAtTheLoadedChunk() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        var loaded = chunk(source);
        var world = world(source, manager, loaded);
        loaded.written.put(1, VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.JUNGLE));
        assertSame(BiomeGenBase.jungle, world.getBiomeGenForCoords(6, 1));
        var seen = new java.util.ArrayList<Object>();
        new OldLand.Land(new OldLand.Maker() {
            @Override
            public OldLand.Bare bare(int cx, int cz) {
                return new OldLand.Bare(new ChunkPos(cx, cz), net.minecraft.world.level.LevelHeightAccessor.create(0, 256),
                        new net.minecraft.core.MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable()) {
                            @Override
                            public Holder.Reference<Biome> getHolderOrThrow(net.minecraft.resources.ResourceKey<Biome> key) {
                                return null;
                            }
                        });
            }

            @Override
            public void shape(ChunkAccess chunk) {
                seen.add(world.getBiomeGenForCoords(6, 1));
            }
        }).column(6, 1);
        assertEquals(java.util.List.of(BiomeGenBase.plains), seen);
        assertSame(BiomeGenBase.jungle, world.getBiomeGenForCoords(6, 1));
    }

    @Test
    void aChunkReadFromDiskIsAskedTheSameWay() throws Exception {
        var manager = new Border1710();
        var source = source(manager); // nothing generated: no cell is known
        var world = world(source, manager, chunk(source));
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(4, 0));
        assertSame(BiomeGenBase.plains, world.getBiomeGenForCoords(5, 0));
    }

    @Test
    void withoutAChunkTheManagerIsAskedOnceForAColumn() throws Exception {
        var manager = new Border1710();
        var world = world(source(manager), manager, null);
        for (int i = 0; i < 3; i++) assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(4, 7));
        assertEquals(1, manager.asked, "no other column, and not again");
    }

    /** The generator's own array costs the manager nothing and answers the server thread without its lock. */
    @Test
    void theArrayOfAGeneratedChunkIsKept() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        int asked = manager.asked;
        int[] ids = new int[256];
        for (int i = 0; i < 256; i++) ids[i] = ((i & 15) < 5 ? BiomeGenBase.desert : BiomeGenBase.plains).biomeID;
        source.rememberGenerated(0, 0, ids);
        assertSame(BiomeGenBase.desert, source.exactLegacy(4, 15));
        assertSame(BiomeGenBase.plains, source.exactLegacy(5, 15));
        assertEquals(asked, manager.asked);
    }

    @Test
    void anArrayThatIsNotTheManagersIsNot() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(0, 0, 0, null);
        int[] ids = new int[256];
        source.rememberGenerated(0, 0, null);
        source.rememberGenerated(0, 0, ids); // oceans: a generator that never filled it in
        assertNull(source.exactLegacy(0, 0));
        Arrays.fill(ids, -1);
        source.rememberGenerated(0, 0, ids);
        assertNull(source.exactLegacy(0, 0));
        Arrays.fill(ids, BiomeGenBase.plains.biomeID);
        source.rememberGenerated(1, 0, ids);
        assertSame(BiomeGenBase.plains, source.exactLegacy(16, 0));
        source.rememberGenerated(400, 0, ids);
        assertNull(source.exactLegacy(6400, 0), "no cell of it is known");
    }

    /** A pack with raised limits has biomes above 255; such an id is not the biome its lower byte names. */
    @Test
    void anIdAbove255IsNotItsLowerByte() throws Exception {
        var manager = new Border1710();
        var source = source(manager);
        source.getNoiseBiome(16 >> 2, 0, 0, null); // chunk 1,0: plains everywhere
        int[] ids = new int[256];
        Arrays.fill(ids, 256 + BiomeGenBase.plains.biomeID);
        source.rememberGenerated(1, 0, ids);
        assertNull(source.exactLegacy(16, 0));
        Arrays.fill(ids, BiomeGenBase.plains.biomeID);
        source.rememberGenerated(1, 0, ids);
        assertSame(BiomeGenBase.plains, source.exactLegacy(16, 0));
    }

    /** As the old constructor left it. */
    @Test
    void aNewChunksArrayIsUnsetAndAsksTheManager() {
        Chunk.mcc$beginDetached();
        Chunk chunk;
        try {
            chunk = new Chunk(null, 0, 0);
        } finally {
            Chunk.mcc$endDetached();
        }
        assertNull(chunk.mcc$ownBiomes(), "not touched");
        for (byte id : chunk.getBiomeArray()) assertEquals(-1, id);
        assertSame(BiomeGenBase.desert, chunk.getBiomeGenForWorldCoords(2, 2, new Border1710()));
        assertEquals(BiomeGenBase.desert.biomeID, chunk.getBiomeArray()[2 << 4 | 2]);
        assertEquals(-1, chunk.getBiomeArray()[0]);
        assertTrue(chunk.mcc$hasArrays());
        assertFalse(chunk.mcc$ownBiomes() == null);
    }
}
