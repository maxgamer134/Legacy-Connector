package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import testmod1122.NamedMachine;
import testmod1122.TiledTerrain1122;

/** The tile entities and mobs a generator puts into the chunk it makes are in the chunk the game gets. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class GeneratorsChunk1122Test {
    private static java.lang.reflect.Field type;
    private static Object before;
    private static NamedMachine machine;
    private static MappedRegistry<Biome> biomes;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (BuiltInRegistries.BLOCK instanceof MappedRegistry<?> r) r.unfreeze();
        if (BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof MappedRegistry<?> r) r.unfreeze();
        machine = new NamedMachine();
        machine.setRegistryName(new ResourceLocation("generatorschunk", "machine"));
        var modern = new Legacy1122EntityBlock(machine, BlockBehaviour.Properties.of());
        machine.mcc$modern = modern;
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, modern).build(null));
        biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().forEach(b -> biomes.register(b.key(), b.value(), RegistrationInfo.BUILT_IN));
        biomes.freeze();
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private TiledTerrain1122 mod;

    @BeforeEach
    void generator() throws Exception {
        mod = new TiledTerrain1122();
        mod.world = WorldBridge1122.wrap(BlocksLevel.of(Map.of()).withServer());
    }

    private ChunkAccess generate(int x, int z) throws Exception {
        var generator = new LegacyChunkGenerator1122(7, new FixedBiomeSource(biomes.getHolderOrThrow(Biomes.PLAINS)));
        Allocated.set(generator, LegacyChunkGenerator1122.class, "legacy", mod);
        Allocated.set(generator, LegacyChunkGenerator1122.class, "lanesChecked", 1); // one instance
        var chunk = new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        return generator.fillFromNoise(null, null, null, chunk).join();
    }

    @Test
    void aTileEntityOfTheMakerIsInTheGamesChunk() throws Exception {
        var mine = new NamedMachine.Tile();
        var at = new BlockPos(-29, 40, 69);
        mod.blocks = primer -> primer.setBlockState(3, 40, 5, machine.getDefaultState());
        mod.builds = chunk -> chunk.addTileEntity(at, mine);
        ChunkAccess done = generate(-2, 4);
        var host = assertInstanceOf(Legacy1122BlockEntity.class, done.getBlockEntity(new net.minecraft.core.BlockPos(-29, 40, 69)));
        assertSame(mine, host.legacy());
        assertEquals(at, mine.getPos());
    }

    @Test
    void theOneTheChunkMadeWhenAsked() throws Exception {
        mod.blocks = primer -> primer.setBlockState(8, 20, 8, machine.getDefaultState());
        mod.builds = chunk -> {
            var tile = chunk.getTileEntity(new BlockPos(8, 20, 8), Chunk.EnumCreateEntityType.IMMEDIATE);
            if (tile instanceof NamedMachine.Tile named) named.name = "gold";
        };
        ChunkAccess done = generate(0, 0);
        var host = assertInstanceOf(Legacy1122BlockEntity.class, done.getBlockEntity(new net.minecraft.core.BlockPos(8, 20, 8)));
        assertEquals("gold", ((NamedMachine.Tile) host.legacy()).name);
        assertNull(done.getBlockEntity(new net.minecraft.core.BlockPos(8, 21, 8)));
    }

    /** The chunk keeps what the mob saves, also what was set after it was added; one elsewhere, dead or taken out again is not there. */
    @Test
    void aMobOfTheMakerIsInTheGamesChunk() throws Exception {
        var mobs = new java.util.ArrayList<testmod1122.Animals1122.Pig>();
        for (int i = 0; i < 5; i++) mobs.add(org.kylebeep.legacyconnector.v1_12_2.entity.HostedMob1122.of(testmod1122.Animals1122.Pig.class));
        mod.builds = chunk -> {
            for (var pig : mobs) pig.setPosition(-28.5, 41, 69.5);
            mobs.get(1).setPosition(-28.5, 300, 69.5);
            mobs.get(2).setPosition(40.5, 41, 69.5);
            for (var pig : mobs) chunk.addEntity(pig);
            mobs.get(0).setSaddled(true);
            mobs.get(3).setDead();
            chunk.removeEntity(mobs.get(4));
            assertEquals(1, chunk.getEntityLists()[15].size());
        };
        var saved = ((ProtoChunk) generate(-2, 4)).getEntities();
        assertEquals(java.util.List.of(mobs.get(0).mcc$modern().getUUID(), mobs.get(1).mcc$modern().getUUID()), saved.stream().map(t -> t.getUUID("UUID")).toList());
        var at = saved.get(0).getList("Pos", 6);
        assertEquals(java.util.List.of(-28.5, 41.0, 69.5), java.util.List.of(at.getDouble(0), at.getDouble(1), at.getDouble(2)));
        assertEquals(true, saved.get(0).getBoolean("Saddle"));
        assertEquals(300.0, saved.get(1).getList("Pos", 6).getDouble(1));
    }

    /** A population beside a chunk puts a mob into it: the game's chunk gets it from the region, once, and nothing is kept for later. */
    @Test
    void oneAddedByTheNeighboursPopulationGoesToTheRegion(@org.junit.jupiter.api.io.TempDir java.nio.file.Path saves) throws Exception {
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("a")) {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            // the test's thread is one that generates, not the server's; the old chunk provider asks for the save folder
            Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "serverThread", null);
            Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", access);
            Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.OVERWORLD);
            addedToTheRegion(level);
        }
    }

    private static void addedToTheRegion(BlocksLevel level) throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.readable().in(level);
        var pig = org.kylebeep.legacyconnector.v1_12_2.entity.HostedMob1122.of(testmod1122.Animals1122.Pig.class);
        ((BlocksLevel) pig.mcc$modern().level()).entities.clear(); // it is new: no level has it yet
        pig.setPosition(20.5, 41, 4.5);
        WorldBridge1122.wrap(region).getChunk(1, 0).addEntity(pig);
        assertEquals(java.util.List.of(pig.mcc$modern()), region.entities);
    }

    /** One of the game's own blocks. */
    @Test
    void aSpawnerKeepsItsMob() throws Exception {
        mod.blocks = primer -> primer.setBlockState(4, 30, 4, Blocks.MOB_SPAWNER.getDefaultState());
        mod.builds = chunk -> {
            var spawner = new TileEntityMobSpawner();
            spawner.getSpawnerBaseLogic().setEntityId(new ResourceLocation("minecraft", "blaze"));
            chunk.addTileEntity(new BlockPos(4, 30, 4), spawner);
        };
        ChunkAccess done = generate(0, 0);
        var spawner = assertInstanceOf(SpawnerBlockEntity.class, done.getBlockEntity(new net.minecraft.core.BlockPos(4, 30, 4)));
        assertEquals("minecraft:blaze", spawner.getSpawner().save(new net.minecraft.nbt.CompoundTag()).getCompound("SpawnData").getCompound("entity").getString("id"));
    }
}
