package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature;
import testmod1710.Broken1710;
import testmod1710.OwnKinds1710;

/** The flowers bone meal grows on grass: BiomeGenBase.plantFlower in 1.7.10, ForgeHooks.plantGrass up to 1.6.4. */
class BoneMealFlowersTest {
    private final Broken1710.Yard yard = new Broken1710.Yard();

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @BeforeEach
    void grass() {
        yard.setBlock(0, 63, 0, Blocks.grass, 0, 3);
        yard.setBlock(0, 64, 0, Blocks.air, 0, 3);
        yard.light = 15;
    }

    private Block grown() {
        return yard.getBlock(0, 64, 0);
    }

    private static BiomeGenBase own(int id) {
        var biome = new BiomeGenBase(id, false) {};
        biome.flowers.clear();
        biome.addFlower(Blocks.red_flower, 1, 10);
        return biome;
    }

    @Test
    void aModsBiomeGrowsItsOwn() throws Exception {
        var owner = BiomeGenBase.class.getDeclaredField("mcc$owner");
        owner.setAccessible(true);
        var biome = own(241);
        owner.set(biome, "testmod");
        assertTrue(biome.mcc$boneMealFlower(yard, new OwnKinds1710.Dice(0), 0, 64, 0));
        assertSame(Blocks.red_flower, grown());
        assertEquals(1, yard.getBlockMetadata(0, 64, 0));
        assertFalse(BiomeGenBase.plains.mcc$boneMealFlower(yard, new OwnKinds1710.Dice(0), 0, 64, 0));
    }

    @Test
    void aModsBiomeListsThem() throws Exception {
        var json = LegacyBiomes.class.getDeclaredMethod("biomeJson", BiomeGenBase.class);
        json.setAccessible(true);
        var steps = ((JsonObject) json.invoke(null, own(242))).getAsJsonArray("features");
        assertEquals(LegacyFlowerFeature.STEP + 1, steps.size());
        var last = steps.get(LegacyFlowerFeature.STEP).getAsJsonArray();
        assertEquals(LegacyFlowerFeature.ID, last.get(last.size() - 1).getAsString());
        Map<String, Supplier<byte[]>> files = new HashMap<>();
        new org.kylebeep.legacyconnector.core.pack.CoreData().contribute(net.minecraft.server.packs.PackType.SERVER_DATA, files);
        // the kind the game looks for, and nothing of it in the land
        assertEquals("minecraft:flower", file(files, "configured_feature").get("type").getAsString());
        assertEquals(0, file(files, "placed_feature").getAsJsonArray("placement").get(0).getAsJsonObject().get("count").getAsInt());
    }

    private static JsonObject file(Map<String, Supplier<byte[]>> files, String kind) {
        return JsonParser.parseString(new String(files.get("data/legacyconnector/worldgen/" + kind + "/legacy_flowers.json").get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** 10 weight of tulips, 20 of poppies... 102 in all are the game's own; the mod's 50 come after them. */
    @Test
    void whatAModAddsToTheGamesBiome() {
        var plains = BiomeGenBase.plains;
        var before = List.copyOf(plains.flowers);
        assertFalse(plains.mcc$plantAdded(yard, new OwnKinds1710.Dice(200), 0, 64, 0));
        try {
            plains.addFlower(Blocks.brown_mushroom, 0, 50);
            assertTrue(BiomeGenBase.mcc$flowersChanged());
            assertFalse(plains.mcc$plantAdded(yard, new OwnKinds1710.Dice(101), 0, 64, 0));
            assertTrue(yard.isAirBlock(0, 64, 0));
            plains.flowers.remove(plains.flowers.size() - 1);
            plains.addFlower(Blocks.red_flower, 1, 50);
            assertTrue(plains.mcc$plantAdded(yard, new OwnKinds1710.Dice(102), 0, 64, 0));
            assertSame(Blocks.red_flower, grown());
        } finally {
            plains.flowers.clear();
            plains.flowers.addAll(before);
        }
        assertFalse(BiomeGenBase.mcc$flowersChanged());
    }

    /** Without one of its flowers the game may not choose for itself: it could plant the one that was taken away. */
    @Test
    void whatAModTookAwayDoesNotGrow() {
        var plains = BiomeGenBase.plains;
        var before = List.copyOf(plains.flowers);
        try {
            plains.flowers.removeIf(f -> f.block == Blocks.red_flower && f.metadata == 0);
            assertEquals(before.size() - 1, plains.flowers.size());
            int total = plains.flowers.stream().mapToInt(f -> f.itemWeight).sum();
            for (int dice = 0; dice < total; dice++) {
                yard.setBlock(0, 64, 0, Blocks.air, 0, 3);
                assertTrue(plains.mcc$plantAdded(yard, new OwnKinds1710.Dice(dice), 0, 64, 0), "number " + dice);
                assertFalse(yard.isAirBlock(0, 64, 0), "number " + dice);
                assertFalse(grown() == Blocks.red_flower && yard.getBlockMetadata(0, 64, 0) == 0, "a poppy at number " + dice);
            }
        } finally {
            plains.flowers.clear();
            plains.flowers.addAll(before);
        }
    }

    /** An old mod's own bone meal on grass that has a plant on it; the game's own call meanwhile, and one after it, are not taken for it. */
    @Test
    void anOldModsBoneMealIsKnownForItsBlockOnly() throws Exception {
        var at = new net.minecraft.core.BlockPos(0, 63, 0);
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of(at, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(),
                at.above(), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState()));
        var grass = org.kylebeep.legacyconnector.mixin.mixinextras.GrassBoneMealFlowersMixin.class.getDeclaredMethod("legacyconnector$oldBoneMeal", boolean.class,
                net.minecraft.world.level.LevelReader.class, net.minecraft.core.BlockPos.class, net.minecraft.world.level.block.state.BlockState.class);
        grass.setAccessible(true);
        var mixin = org.kylebeep.legacyconnector.Allocated.of(Mixed.class);
        var known = new java.util.ArrayList<Boolean>();
        boolean[] fails = new boolean[1];
        var blocks = new HashMap<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>(Map.of(at,
                net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), at.above(), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState())) {
            private void ask(Object pos) {
                if (!at.equals(pos)) return;
                try {
                    known.add((Boolean) grass.invoke(mixin, false, level, at, null));
                    known.add((Boolean) grass.invoke(mixin, false, level, at.east(), null));
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
                if (fails[0]) throw new IllegalStateException();
            }

            @Override
            public net.minecraft.world.level.block.state.BlockState get(Object pos) {
                ask(pos);
                return super.get(pos);
            }

            @Override
            public net.minecraft.world.level.block.state.BlockState getOrDefault(Object pos, net.minecraft.world.level.block.state.BlockState other) {
                ask(pos);
                return super.getOrDefault(pos, other);
            }
        };
        org.kylebeep.legacyconnector.Allocated.set(level, org.kylebeep.legacyconnector.BlocksLevel.class, "blocks", blocks);
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        legacyconnector.v1_7_10.net.minecraft.item.ItemDye.applyBonemeal(null, world, 0, 63, 0, null);
        assertEquals(List.of(true, false), known.subList(0, 2), "1.7.10");
        known.clear();
        var grow = legacyconnector.v1_12_2.net.minecraft.item.ItemDye.class.getDeclaredMethod("mcc$grow", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class,
                net.minecraft.world.level.Level.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, net.minecraft.world.entity.player.Player.class, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.class);
        grow.setAccessible(true);
        grow.invoke(null, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DYE, 1, 15), level,
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 63, 0), null, null);
        assertEquals(List.of(true, false), known.subList(0, 2), "1.12.2");
        known.clear();
        net.minecraft.world.item.BoneMealItem.applyBonemeal(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, at, null);
        assertEquals(List.of(false, false), known.subList(0, 2), "the game's own afterwards");
        fails[0] = true;
        known.clear();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> legacyconnector.v1_7_10.net.minecraft.item.ItemDye.applyBonemeal(null, world, 0, 63, 0, null));
        assertFalse((Boolean) grass.invoke(mixin, false, level, at, null), "after one that threw");
        assertTrue((Boolean) grass.invoke(mixin, true, level, at, null), "what the game allows stays allowed");
    }

    private static class Mixed extends org.kylebeep.legacyconnector.mixin.mixinextras.GrassBoneMealFlowersMixin {}

    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome(String id) {
        return net.minecraft.core.Holder.Reference.createStandAlone(new net.minecraft.core.HolderOwner<>() {},
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.ResourceLocation.parse(id)));
    }

    /** A biome the old game did not have reads as the plains there; what mods gave the plains does not grow in it. */
    @Test
    void whatIsAddedToThePlainsStaysOutOfOtherModsBiomes() {
        for (var added : List.of(LegacyBiomes.FLOWERS, org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomes1122.FLOWERS)) {
            int[] asked = new int[1];
            var level = (net.minecraft.world.level.WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[] {net.minecraft.world.level.WorldGenLevel.class}, (proxy, method, args) -> {
                        asked[0]++;
                        throw new IllegalStateException(method.getName());
                    });
            assertFalse(added.plantAdded(level, biome("othermod:meadow"), net.minecraft.core.BlockPos.ZERO));
            assertEquals(0, asked[0], "the land is not even looked at");
            org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> added.plantAdded(level, biome("minecraft:plains"), net.minecraft.core.BlockPos.ZERO));
        }
    }

    @Test
    void forgesGrassHasDandelionsAndPoppies() {
        for (int dice : new int[] {0, 19, 20, 29}) {
            yard.setBlock(0, 64, 0, Blocks.air, 0, 3);
            yard.rand = new OwnKinds1710.Dice(dice);
            ForgeHooks.plantGrass(yard, 0, 64, 0);
            assertSame(dice < 20 ? Blocks.yellow_flower : Blocks.red_flower, grown(), "" + dice);
        }
    }

    @Test
    void plantsAddedToAllGrass() throws Exception {
        var list = ForgeHooks.class.getDeclaredField("grassList");
        list.setAccessible(true);
        var flowers = List.<ConfiguredFeature<?, ?>>of();
        assertFalse(ForgeHooks.mcc$grassPlants());
        try {
            MinecraftForge.addGrassPlant(Blocks.red_flower, 1, 10);
            yard.rand = new OwnKinds1710.Dice(29);
            assertFalse(ForgeHooks.mcc$plantAdded(yard, 0, 64, 0));
            yard.rand = new OwnKinds1710.Dice(30);
            assertTrue(ForgeHooks.mcc$plantAdded(yard, 0, 64, 0));
            assertSame(Blocks.red_flower, grown());
            assertEquals(1, yard.getBlockMetadata(0, 64, 0));
            LegacyFlowerFeature.addSource(LegacyBiomes.FLOWERS);
            var asked = LegacyFlowerFeature.withAdded(flowers);
            assertNotSame(flowers, asked);
            assertSame(Feature.FLOWER, asked.get(0).feature());
            var patch = assertInstanceOf(RandomPatchConfiguration.class, asked.get(0).config());
            assertInstanceOf(LegacyFlowerFeature.class, patch.feature().value().feature().value().feature());
        } finally {
            ((List<?>) list.get(null)).clear();
        }
        assertSame(flowers, LegacyFlowerFeature.withAdded(flowers));
    }
}
