package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBigMushroom;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDesertWells;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDungeons;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenEndGateway;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenEndIsland;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenEndPodium;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenFossils;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenGlowStone2;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenIceSpike;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGeneratorBonusChest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * 1.12.2's dungeon, fossil, huge mushroom, second glowstone, desert well, ice spike, bonus chest and the End's gateway, island and podium, called by a mod, build
 * what the original classes build: the same blocks, loot tables with their seeds, spawners, answers and random numbers afterwards. What the originals did is in
 * {@code legacyconnector/build-generators/1.12.2.txt}.
 */
class BuildGeneratorsTest {
    private static org.kylebeep.legacyconnector.TagsForTests tags;
    private static net.minecraft.core.RegistryAccess registries;
    private static net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess save;
    private static net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates;

    @BeforeAll
    static void boot(@TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER) Path folder) throws Exception {
        GameForTests.boot();
        tags = OldGenerators.tags();
        // the game's own features, for a shim that hands one of these generators to them
        var features = new net.minecraft.core.MappedRegistry<>(Registries.CONFIGURED_FEATURE, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.CONFIGURED_FEATURE).listElements()
                .forEach(f -> features.register(f.key(), f.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        var all = new ArrayList<net.minecraft.core.Registry<?>>(List.of(features));
        net.minecraft.core.registries.BuiltInRegistries.REGISTRY.forEach(all::add);
        registries = new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(all);
        save = net.minecraft.world.level.storage.LevelStorageSource.createDefault(folder).createAccess("builds");
        templates = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager(new net.minecraft.server.packs.resources.MultiPackResourceManager(
                net.minecraft.server.packs.PackType.SERVER_DATA, List.of(net.minecraft.server.packs.repository.ServerPacksSource.createVanillaPackSource())), save,
                net.minecraft.util.datafix.DataFixers.getDataFixer(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup());
    }

    @AfterAll
    static void untag() throws Exception {
        tags.close();
        save.close();
    }

    private static WorldGenerator generator(String name) {
        return switch (name) {
            case "dungeon" -> new WorldGenDungeons();
            case "fossil" -> new WorldGenFossils();
            case "mushroom" -> new WorldGenBigMushroom();
            case "mushroom brown" -> new WorldGenBigMushroom(Blocks.BROWN_MUSHROOM_BLOCK);
            case "mushroom red" -> new WorldGenBigMushroom(Blocks.RED_MUSHROOM_BLOCK);
            case "glowstone" -> new WorldGenGlowStone2();
            case "well" -> new WorldGenDesertWells();
            case "ice spike" -> new WorldGenIceSpike();
            case "bonus chest" -> new WorldGeneratorBonusChest();
            case "gateway" -> new WorldGenEndGateway();
            case "island" -> new WorldGenEndIsland();
            case "podium" -> new WorldGenEndPodium(false);
            case "podium active" -> new WorldGenEndPodium(true);
            default -> throw new AssertionError(name);
        };
    }

    private static final Map<String, Map<BlockPos, BlockState>> LANDS = new HashMap<>();

    private static Map<BlockPos, BlockState> land(String name) {
        var land = new HashMap<BlockPos, BlockState>();
        for (int x = BuildGenerators.FROM; x < BuildGenerators.TO; x++) for (int z = BuildGenerators.FROM; z < BuildGenerators.TO; z++) for (int y = BuildGenerators.LOW; y < BuildGenerators.HIGH; y++) {
            int block = BuildGenerators.land(name, x, y, z);
            if (block != 0) land.put(new BlockPos(x, y, z), StatesBridge1122.toModern(Block.getBlockById(block >> 4).getStateFromMeta(block & 15)));
        }
        return land;
    }

    private static final class Ours implements BuildGenerators.Game {
        final GenRegionForTests region;
        final Map<BlockPos, BlockState> start;
        final World world;
        final WorldGenerator generator;

        Ours(String name) {
            start = LANDS.computeIfAbsent(name, BuildGeneratorsTest::land);
            region = OldGenerators.region(start);
            try {
                Allocated.set(region.getLevel(), BlocksLevel.class, "registries", registries);
                Allocated.set(region.getLevel().getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", save);
                Allocated.set(region.getLevel().getServer(), net.minecraft.server.MinecraftServer.class, "structureTemplateManager", templates);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) region.withTiles(x, z);
            world = WorldBridge1122.wrap(region);
            generator = generator(name);
        }

        int block(BlockPos p) {
            var state = world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ()));
            return Block.getIdFromBlock(state.getBlock()) << 4 | state.getBlock().getMetaFromState(state);
        }

        @Override
        public boolean generate(Random random, int x, int y, int z) {
            return generator.generate(world, random, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
        }

        @Override
        public List<int[]> changed() {
            var changed = new ArrayList<int[]>();
            region.blocks.forEach((p, state) -> {
                if (start.getOrDefault(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()) != state) changed.add(new int[] {p.getX(), p.getY(), p.getZ(), block(p)});
            });
            return changed;
        }

        @Override
        public List<String> tiles() {
            var tiles = new ArrayList<String>();
            region.blocks.forEach((p, state) -> {
                if (!state.hasBlockEntity() || start.get(p) == state) return;
                String at = p.getX() + " " + p.getY() + " " + p.getZ() + " ";
                var tile = region.getBlockEntity(p);
                if (tile instanceof RandomizableContainerBlockEntity chest) tiles.add(at + (chest.getLootTable() == null ? null : chest.getLootTable().location()) + " " + chest.getLootTableSeed());
                else if (tile instanceof SpawnerBlockEntity spawner) {
                    tiles.add(at + spawner.saveWithoutMetadata(region.getLevel().registryAccess()).getCompound("SpawnData").getCompound("entity").getString("id"));
                }
            });
            return tiles;
        }
    }

    @Test
    void asTheOriginal() throws Exception {
        Map<String, List<BuildGenerators.Call>> then;
        try (var in = BuildGeneratorsTest.class.getResourceAsStream("/legacyconnector/build-generators/1.12.2.txt")) {
            then = BuildGenerators.read(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
        assertEquals(BuildGenerators.names(), List.copyOf(then.keySet()));
        var wrong = new ArrayList<String>();
        for (String name : then.keySet()) {
            var probe = new Ours(name);
            probe.start.keySet().forEach(p -> assertEquals(BuildGenerators.land(name, p.getX(), p.getY(), p.getZ()), probe.block(p), name + ": the land is the original's at " + p));
            var original = then.get(name);
            List<BuildGenerators.Call> now;
            String error = "";
            try {
                now = BuildGenerators.run(name, Ours::new);
            } catch (RuntimeException | LinkageError e) {
                now = List.of();
                error = " " + e + " " + List.of(e.getStackTrace()).subList(0, Math.min(6, e.getStackTrace().length));
            }
            int answers = 0, lands = 0, numbers = 0, first = -1;
            long blocks = 0, before = 0;
            for (int i = 0; i < original.size(); i++) {
                var o = original.get(i);
                var n = i < now.size() ? now.get(i) : null;
                before += o.blocks();
                blocks += n == null ? 0 : n.blocks();
                boolean answer = n == null || o.yes() != n.yes(), land = n == null || o.blocks() != n.blocks() || o.sum() != n.sum(), number = n == null || o.next() != n.next();
                if (answer) answers++;
                if (land) lands++;
                if (number) numbers++;
                if ((answer || land || number) && first < 0) first = i;
            }
            System.out.println("BUILDS " + name + ": original " + before + " blocks in " + original.size() + " calls, now " + blocks + "; answer other in " + answers + ", land in " + lands
                    + ", next number in " + numbers + (first < 0 ? "" : ", first with seed " + BuildGenerators.seed(first) + ": original " + original.get(first).blocks() + ", now "
                    + (now.isEmpty() ? "none" : now.get(first).blocks())) + error);
            if (first >= 0) wrong.add(name);
        }
        assertEquals(List.of(), wrong);
    }
}
