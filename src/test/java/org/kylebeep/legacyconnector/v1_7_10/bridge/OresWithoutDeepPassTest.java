package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators;
import org.kylebeep.legacyconnector.core.worldgen.OreSpread;
import org.kylebeep.legacyconnector.core.worldgen.OwnLandForTests;

/** An overworld that a mod makes, with the floor at -64, runs no deep pass: the generators of the other version place all their ores there. */
class OresWithoutDeepPassTest {
    private static final Map<Block, List<TagKey<Block>>> BEFORE = new HashMap<>();
    /** Single ores, so far from each other that each is a vein of its own. */
    private static final int[] SIDE = {0, 11, 22}, HEIGHT = {5, 16, 27, 38, 49, 60};
    private static final int ALL = 54;

    public static final class Ores1710 implements legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator {
        @Override
        public void generate(Random random, int chunkX, int chunkZ, legacyconnector.v1_7_10.net.minecraft.world.World world,
                legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider generator, legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider provider) {
            for (int x : SIDE) for (int z : SIDE) for (int y : HEIGHT) world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore, 0, 2);
        }
    }

    public static final class Ores1122 implements legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator {
        @Override
        public void generate(Random random, int chunkX, int chunkZ, legacyconnector.v1_12_2.net.minecraft.world.World world,
                legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator generator, legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider provider) {
            var ore = legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE.getDefaultState();
            for (int x : SIDE) for (int z : SIDE) for (int y : HEIGHT) world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z), ore, 2);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        OwnLandForTests.register();
        bind(Blocks.STONE, List.of(BlockTags.BASE_STONE_OVERWORLD));
        bind(Blocks.IRON_ORE, List.of(Tags.Blocks.ORES));
        OresGivingWay1710.forget();
    }

    @AfterAll
    static void tagsAsBefore() {
        BEFORE.forEach(OresWithoutDeepPassTest::bindNow);
        OresGivingWay1710.forget();
        OreSpread.reset();
    }

    private static void bind(Block block, List<TagKey<Block>> tags) {
        BEFORE.put(block, block.builtInRegistryHolder().tags().toList());
        bindNow(block, tags);
    }

    private static void bindNow(Block block, List<TagKey<Block>> tags) {
        try {
            var m = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private interface Run {
        void on(WorldGenLevel land) throws ReflectiveOperationException;
    }

    private static LegacyGenerators.Generator generator(Object generator, Run run) {
        return new LegacyGenerators.Generator(generator, "listed", (level, x, z) -> {
            try {
                run.on(level);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** The run the layer lists for a 1.12.2 generator. */
    private static LegacyGenerators.Generator of1122() throws ReflectiveOperationException {
        var ores = new Ores1122();
        var one = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.class.getDeclaredMethod("generateOne", WorldGenLevel.class, int.class, int.class,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator.class, String.class);
        one.setAccessible(true);
        return generator(ores, land -> one.invoke(null, land, 0, 0, ores, "listed"));
    }

    /** The same for 1.7.10, after a deep pass of a world made before has shown that it places ores. */
    private static LegacyGenerators.Generator of1710() throws ReflectiveOperationException {
        var ores = new Ores1710();
        var lock = org.kylebeep.legacyconnector.core.LegacyModLocks.of(ores);
        DeepLayer1710.register(ores, 0, lock);
        DeepLayer1710.learn(Ores1710.class.getName(), true, false);
        var entry = Class.forName(WorldGenBridge.class.getName() + "$Entry").getDeclaredConstructors()[0];
        entry.setAccessible(true);
        Object listed = entry.newInstance(ores, 0, lock, "listed");
        var one = WorldGenBridge.class.getDeclaredMethod("generateOne", WorldGenLevel.class, int.class, int.class, listed.getClass());
        one.setAccessible(true);
        return generator(ores, land -> one.invoke(null, land, 0, 0, listed));
    }

    /** How many of the ores are there after {@code run}, in stone from y=0 up. */
    private static long placed(java.nio.file.Path saves, LegacyGenerators.Generator generator, Run run) throws Exception {
        try (var access = LevelStorageSource.createDefault(saves).createAccess("a" + System.identityHashCode(generator))) {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
            Allocated.set(level, Level.class, "dimension", Level.OVERWORLD);
            Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", new Thread()); // land is made on another one
            OwnLandForTests.listing(level, Map.of("ores", generator));
            var region = GenRegionForTests.modernHeights().in(level);
            for (int x : SIDE) for (int z : SIDE) for (int y = 0; y < 64; y++) region.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
            run.on(region);
            return region.blocks.values().stream().filter(state -> state.is(Blocks.IRON_ORE)).count();
        }
    }

    @Test
    void a1122GeneratorInTheLandOfA1710Mod(@TempDir java.nio.file.Path saves) throws Exception {
        assertEquals(ALL, placed(saves, of1122(),
                land -> LegacyGenerators.ofOtherVersions(land, 0, 0, 0, legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator.class, false)));
    }

    @Test
    void a1710GeneratorInTheLandOfA1122Mod(@TempDir java.nio.file.Path saves) throws Exception {
        assertEquals(ALL, placed(saves, of1710(),
                land -> LegacyGenerators.ofOtherVersions(land, 0, 0, 0, legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator.class, false)));
    }

    /** In the game's own land the deep passes place the rest, also after a run in a mod's land on the same thread. */
    @Test
    void inTheGamesLandTheyLeaveTheOthersToTheDeepPasses(@TempDir java.nio.file.Path saves) throws Exception {
        for (var generator : List.of(of1122(), of1710())) {
            long there = placed(saves, generator, land -> generator.runner().run(land, 0, 0));
            assertTrue(there > 0 && there < ALL / 2, generator.generator().getClass().getSimpleName() + " " + there);
        }
    }
}
