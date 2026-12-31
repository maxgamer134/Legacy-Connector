package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.HostedMob1710;
import testmod1710.Border1710;
import testmod1710.TiledTerrain1710;

/** What a generator puts into the chunk it makes besides blocks, its tile entities, mobs and biomes, is in the chunk the game gets. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class GeneratorsChunk1710Test {
    private static java.lang.reflect.Field type;
    private static Object before;
    private static TiledTerrain1710.Safe safe;
    private static MappedRegistry<Biome> biomes;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (BuiltInRegistries.BLOCK instanceof MappedRegistry<?> r) r.unfreeze();
        if (BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof MappedRegistry<?> r) r.unfreeze();
        safe = new TiledTerrain1710.Safe();
        var modern = (net.minecraft.world.level.block.Block) LegacyBlockCore.create(safe);
        safe.mcc$modern = modern;
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, modern).build(null));
        biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().forEach(b -> biomes.register(b.key(), b.value(), RegistrationInfo.BUILT_IN));
        biomes.freeze();
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private TiledTerrain1710 mod;
    private LegacyBiomeSource source;
    private LegacyChunkGenerator generator;

    @BeforeEach
    void dimension() throws Exception {
        source = new LegacyBiomeSource(7, HolderSet.direct(biomes.holders().toList()));
        Allocated.set(source, LegacyBiomeSource.class, "manager", new Border1710());
        generator = new LegacyChunkGenerator(7, source, "");
        mod = new TiledTerrain1710();
        // a live world: whoever asks it for the chunk being made fails here
        mod.world = Allocated.of(NoWorld.class);
        Allocated.set(mod.world, World.class, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of())));
        Allocated.set(generator, LegacyChunkGenerator.class, "legacy", mod);
        Allocated.set(generator, LegacyChunkGenerator.class, "modern", new ModernTerrain1710.Decision(null, "off"));
    }

    static class NoWorld extends World {
        NoWorld() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity te) {
            throw new AssertionError("the world would load the chunk that is being made");
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            throw new AssertionError("the world would load the chunk that is being made");
        }

        @Override
        public void removeTileEntity(int x, int y, int z) {
            throw new AssertionError("the world would load the chunk that is being made");
        }
    }

    /** The game's chunk, with the biomes of the source as the biome step leaves them. */
    private ProtoChunk empty(int x, int z) {
        var chunk = new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        chunk.fillBiomesFromNoise(source, null);
        chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES); // the game asks for the terrain after that step
        return chunk;
    }

    @Test
    void aTileEntityOfTheMakerIsInTheGamesChunk() {
        var mine = new TiledTerrain1710.Inside();
        mine.held = "a map";
        mod.builds = chunk -> {
            chunk.func_150807_a(3, 40, 5, safe, 1);
            chunk.setBlockTileEntityInChunk(3, 40, 5, mine);
            assertSame(mine, chunk.func_150806_e(3, 40, 5));
        };
        ChunkAccess done = generator.fill(empty(-2, 4), false);
        var host = assertInstanceOf(LegacyBlockEntity.class, done.getBlockEntity(new BlockPos(-29, 40, 69)));
        assertSame(mine, host.legacy());
        assertEquals(List.of(-29, 40, 69), List.of(mine.xCoord, mine.yCoord, mine.zCoord));
        assertFalse(mine.isInvalid());
        assertEquals(1, done.getBlockEntitiesPos().size());
    }

    @Test
    void addedByItsOwnCoordinatesToo() {
        var mine = new TiledTerrain1710.Inside();
        mod.builds = chunk -> {
            chunk.func_150807_a(15, 7, 0, safe, 2);
            mine.xCoord = 31;
            mine.yCoord = 7;
            mine.zCoord = 16;
            chunk.addTileEntity(mine);
        };
        ChunkAccess done = generator.fill(empty(1, 1), false);
        assertSame(mine, assertInstanceOf(LegacyBlockEntity.class, done.getBlockEntity(new BlockPos(31, 7, 16))).legacy());
    }

    /** The usual way of a dungeon: set the block, ask the chunk for its tile entity and fill that. */
    @Test
    void theOneTheChunkMadeWhenAsked() {
        mod.builds = chunk -> {
            chunk.func_150807_a(8, 20, 8, safe, 1);
            ((TiledTerrain1710.Inside) chunk.func_150806_e(8, 20, 8)).held = "gold";
            assertNull(chunk.func_150806_e(8, 21, 8), "air");
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        var host = assertInstanceOf(LegacyBlockEntity.class, done.getBlockEntity(new BlockPos(8, 20, 8)));
        assertEquals("gold", ((TiledTerrain1710.Inside) host.legacy()).held);
    }

    /** One of the game's own blocks. */
    @Test
    void aSpawnerKeepsItsMob() {
        mod.builds = chunk -> {
            chunk.func_150807_a(4, 30, 4, Blocks.mob_spawner, 0);
            var spawner = new TileEntityMobSpawner();
            spawner.func_145881_a().setEntityName("Blaze");
            chunk.setBlockTileEntityInChunk(4, 30, 4, spawner);
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        var spawner = assertInstanceOf(SpawnerBlockEntity.class, done.getBlockEntity(new BlockPos(4, 30, 4)));
        assertEquals("minecraft:blaze", spawner.getSpawner().save(new net.minecraft.nbt.CompoundTag()).getCompound("SpawnData").getCompound("entity").getString("id"));
    }

    /** func_150812_a took a tile entity only where the block has one for its metadata, and the one before it was invalid from then on. */
    @Test
    void theChunkTakesWhatTheOldOneTook() {
        var none = new TiledTerrain1710.Inside();
        var first = new TiledTerrain1710.Inside();
        var second = new TiledTerrain1710.Inside();
        mod.builds = chunk -> {
            chunk.func_150807_a(1, 5, 1, safe, 0);
            chunk.setBlockTileEntityInChunk(1, 5, 1, none);
            chunk.func_150807_a(2, 5, 1, safe, 1);
            chunk.setBlockTileEntityInChunk(2, 5, 1, first);
            chunk.setBlockTileEntityInChunk(2, 5, 1, second);
            chunk.removeTileEntity(2, 5, 1); // of a chunk that is not loaded: nothing
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        assertNull(done.getBlockEntity(new BlockPos(1, 5, 1)));
        assertTrue(first.isInvalid());
        assertSame(second, assertInstanceOf(LegacyBlockEntity.class, done.getBlockEntity(new BlockPos(2, 5, 1))).legacy());
    }

    /** Terrain that is added to the game's own goes only where there was air, and so do its tile entities. */
    @Test
    void noTileEntityWithoutItsBlock() {
        mod.builds = chunk -> {
            for (int x = 0; x < 2; x++) {
                chunk.func_150807_a(x, 5, 1, safe, 1);
                chunk.setBlockTileEntityInChunk(x, 5, 1, new TiledTerrain1710.Inside());
            }
        };
        var chunk = empty(0, 0);
        chunk.setBlockState(new BlockPos(0, 5, 1), net.minecraft.world.level.block.Blocks.END_STONE.defaultBlockState(), false);
        ChunkAccess done = generator.fill(chunk, true);
        assertNull(done.getBlockEntity(new BlockPos(0, 5, 1)));
        assertNotNull(done.getBlockEntity(new BlockPos(1, 5, 1)));
    }

    private static net.minecraft.nbt.CompoundTag only(ProtoChunk chunk) {
        assertEquals(1, chunk.getEntities().size());
        return chunk.getEntities().get(0);
    }

    /** The chunk keeps what the mob saves; what the generator set after it had added the mob is with it. */
    @Test
    void aMobOfTheMakerIsInTheGamesChunk() throws Exception {
        var pig = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        mod.builds = chunk -> {
            pig.setPosition(-28.5, 41, 69.5);
            chunk.addEntity(pig);
            pig.setSaddled(true);
        };
        var done = (ProtoChunk) generator.fill(empty(-2, 4), false);
        var saved = only(done);
        assertEquals("minecraft:zombie", saved.getString("id"), "the type its host has here");
        var at = saved.getList("Pos", 6);
        assertEquals(List.of(-28.5, 41.0, 69.5), List.of(at.getDouble(0), at.getDouble(1), at.getDouble(2)));
        assertTrue(saved.getBoolean("Saddle"));
        assertEquals(pig.mcc$entity.getUUID(), saved.getUUID("UUID"));
    }

    /** Above the sixteen sections it is in the last list; terrain added to the game's own brings its mobs too. */
    @Test
    void eachOnceWhateverItsHeight() throws Exception {
        var low = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        var high = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        mod.builds = chunk -> {
            low.setPosition(1.5, -3, 1.5);
            high.setPosition(1.5, 300, 1.5);
            chunk.addEntity(low);
            chunk.addEntity(high);
        };
        var done = (ProtoChunk) generator.fill(empty(0, 0), true);
        assertEquals(List.of(-3.0, 300.0), done.getEntities().stream().map(t -> t.getList("Pos", 6).getDouble(1)).toList());
    }

    @Test
    void oneTakenOutOrDeadIsNotThere() throws Exception {
        var out = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        var dead = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        var stays = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        mod.builds = chunk -> {
            for (var pig : List.of(out, dead, stays)) {
                pig.setPosition(4.5, 20, 4.5);
                chunk.addEntity(pig);
            }
            chunk.removeEntityAtIndex(out, 1);
            dead.setDead();
        };
        assertEquals(stays.mcc$entity.getUUID(), only((ProtoChunk) generator.fill(empty(0, 0), false)).getUUID("UUID"));
    }

    private static ResourceKey<Biome> at(ChunkAccess chunk, int x, int y, int z) {
        return chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2).unwrapKey().orElseThrow();
    }

    /** The chunk manager says desert up to x=4 and plains from there. */
    @Test
    void biomesTheMakerWroteStand() {
        mod.builds = chunk -> {
            byte[] all = new byte[256];
            Arrays.fill(all, (byte) BiomeGenBase.hell.biomeID);
            chunk.setBiomeArray(all);
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        for (int y = 0; y < 256; y += 60) {
            for (int x = 0; x < 16; x += 4) for (int z = 0; z < 16; z += 4) assertEquals(Biomes.NETHER_WASTES, at(done, x, y, z), x + "," + y + "," + z);
        }
        assertSame(BiomeGenBase.hell, source.exactLegacy(0, 0));
        assertSame(BiomeGenBase.hell, source.exactLegacy(15, 15));
    }

    /** The world was closed between a chunk's terrain and the population of the one beside it, which asks for biomes there: only the chunk still knows. */
    @Test
    void theNextChunksPopulationReadsThemAfterARestart() throws Exception {
        mod.builds = chunk -> {
            byte[] all = new byte[256];
            Arrays.fill(all, (byte) BiomeGenBase.jungle.biomeID);
            chunk.setBiomeArray(all);
        };
        ChunkAccess done = generator.fill(empty(1, 0), false);
        var manager = new Border1710();
        var fresh = new LegacyBiomeSource(7, HolderSet.direct(biomes.holders().toList()));
        Allocated.set(fresh, LegacyBiomeSource.class, "manager", manager);
        var live = generating(Allocated.withGenerator(new LegacyChunkGenerator(7, fresh, "")));
        var bare = new ProtoChunk(new ChunkPos(0, 1), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null); // no biomes yet
        var region = org.kylebeep.legacyconnector.GenRegionForTests.readable().in(live).with(done).with(bare);
        World world = Allocated.of(NoWorld.class);
        Allocated.set(world, World.class, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(region));
        var provider = new legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface();
        provider.worldChunkMgr = manager;
        Allocated.set(world, World.class, "mcc$provider", provider);
        assertSame(BiomeGenBase.jungle, world.getBiomeGenForCoords(16, 0));
        assertSame(BiomeGenBase.jungle, world.getBiomeGenForCoords(24, 8));
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(2, 24), "a chunk without biomes: the manager");
        assertSame(BiomeGenBase.plains, world.getBiomeGenForCoords(1000, 0), "out of reach: the manager");
    }

    /** The test's thread is one that generates, not the server's. */
    private static net.minecraft.server.level.ServerLevel generating(net.minecraft.server.level.ServerLevel level) throws Exception {
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "server", Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class));
        if (level instanceof org.kylebeep.legacyconnector.BlocksLevel blocks) Allocated.set(blocks.withServer().getServer(), net.minecraft.server.MinecraftServer.class, "serverThread", null);
        return level;
    }

    /** A population beside a chunk puts a mob into it: the game's chunk gets it from the region, once, and nothing is kept for later. */
    @Test
    void oneAddedByTheNeighboursPopulationGoesToTheRegion() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.readable().in(generating(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData()));
        var pig = HostedMob1710.of(testmod1710.Saved1710.Pig.class);
        pig.setPosition(20.5, 41, 4.5);
        var beside = World.mcc$wrap(region).getChunkFromChunkCoords(1, 0);
        beside.addEntity(pig);
        assertEquals(List.of(pig.mcc$entity), region.entities);
    }

    @Test
    void columnsItLeftOutStayTheManagers() {
        mod.builds = chunk -> {
            byte[] ids = chunk.getBiomeArray(); // unset
            for (int z = 8; z < 12; z++) for (int x = 8; x < 12; x++) ids[z << 4 | x] = (byte) BiomeGenBase.jungle.biomeID;
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        assertEquals(Biomes.JUNGLE, at(done, 9, 64, 9));
        assertEquals(Biomes.PLAINS, at(done, 12, 64, 9));
        assertEquals(Biomes.DESERT, at(done, 0, 64, 9));
        assertNull(source.exactLegacy(9, 0), "the manager is asked for the others");
    }

    @Test
    void theManagersOwnBiomesChangeNothing() {
        mod.builds = chunk -> {
            byte[] ids = new byte[256];
            for (int i = 0; i < 256; i++) ids[i] = (byte) ((i & 15) < 5 ? BiomeGenBase.desert : BiomeGenBase.plains).biomeID;
            chunk.setBiomeArray(ids);
        };
        ChunkAccess done = generator.fill(empty(0, 0), false);
        assertEquals(Biomes.DESERT, at(done, 0, 64, 0));
        assertEquals(Biomes.PLAINS, at(done, 4, 64, 0));
        assertSame(BiomeGenBase.desert, source.exactLegacy(4, 0));
    }
}
