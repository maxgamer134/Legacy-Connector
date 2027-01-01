package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.Kind;

/** The kinds a mod can deny: asked once per chunk, kept for that chunk's decoration only, and nothing at all without a listener. */
class DeniedKindsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Mod implements DeniedKinds.Source {
        final List<String> posts = java.util.Collections.synchronizedList(new ArrayList<>());
        boolean listens = true;
        java.util.function.BiPredicate<Integer, Kind> denies = (x, kind) -> false;

        @Override
        public boolean listens() {
            return listens;
        }

        @Override
        public Object event(WorldGenLevel level, int chunkX, int chunkZ, Kind kind) {
            return kind == Kind.SPRING_LAVA ? Kind.SPRING_WATER : kind; // one event for both springs, as in 1.7.10
        }

        @Override
        public boolean denies(WorldGenLevel level, int chunkX, int chunkZ, Object event) {
            Kind kind = (Kind) event;
            posts.add(kind + " " + chunkX + "," + chunkZ);
            return denies.test(chunkX, kind);
        }
    }

    private final List<Mod> mods = new ArrayList<>();

    private Mod mod() {
        Mod mod = new Mod();
        mods.add(mod);
        DeniedKinds.addSource(mod);
        return mod;
    }

    @AfterEach
    void removeMods() {
        mods.forEach(DeniedKinds::removeSource);
    }

    /** A level that answers nothing but {@code getLevel} (null); {@code strict} fails on every call. */
    private static WorldGenLevel level(boolean strict) {
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, (proxy, method, args) -> {
            if (strict || !method.getName().equals("getLevel")) throw new AssertionError("called " + method.getName());
            return null;
        });
    }

    /** A tree is a tree however deep a selector holds it, whatever the feature is called and whose it is. */
    @Test
    void treesAreToldByWhatTheFeatureBuilds() {
        var oak = placed(net.minecraft.world.level.levelgen.feature.Feature.TREE, new net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration.TreeConfigurationBuilder(
                net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.simple(net.minecraft.world.level.block.Blocks.OAK_LOG),
                new net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer(4, 2, 0),
                net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.simple(net.minecraft.world.level.block.Blocks.OAK_LEAVES),
                new net.minecraft.world.level.levelgen.feature.foliageplacers.BlobFoliagePlacer(net.minecraft.util.valueproviders.ConstantInt.of(2),
                        net.minecraft.util.valueproviders.ConstantInt.of(0), 3),
                new net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize(1, 0, 1)).build());
        var selector = placed(net.minecraft.world.level.levelgen.feature.Feature.RANDOM_SELECTOR,
                new net.minecraft.world.level.levelgen.feature.configurations.RandomFeatureConfiguration(List.of(), net.minecraft.core.Holder.direct(oak)));
        var ice = placed(net.minecraft.world.level.levelgen.feature.Feature.FREEZE_TOP_LAYER,
                net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration.NONE);
        assertEquals(Kind.TREE, DeniedKinds.grownBy(oak));
        assertEquals(Kind.TREE, DeniedKinds.grownBy(selector));
        assertNull(DeniedKinds.grownBy(ice));
    }

    private static <C extends net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration> net.minecraft.world.level.levelgen.placement.PlacedFeature placed(
            net.minecraft.world.level.levelgen.feature.Feature<C> feature, C config) {
        return new net.minecraft.world.level.levelgen.placement.PlacedFeature(
                net.minecraft.core.Holder.direct(new net.minecraft.world.level.levelgen.feature.ConfiguredFeature<>(feature, config)), List.of());
    }

    /** The level fails on any call, so no random, seed, registry or block is read, and no answers are kept. */
    @Test
    void withoutAListenerNothingIsAskedOrKept() {
        Mod mod = mod();
        mod.listens = false;
        WorldGenLevel level = level(true);
        int[] runs = new int[1];
        DeniedKinds.decorating(level, 2, 3, () -> {
            runs[0]++;
            assertFalse(DeniedKinds.holdsAnswers());
            assertTrue(DeniedKinds.allow(null, level, new BlockPos(32, 0, 48)));
            assertFalse(DeniedKinds.asked(mod, level, 2, 3, Kind.DUNGEON));
        });
        assertEquals(1, runs[0]);
        assertEquals(List.of(), mod.posts);
        assertFalse(DeniedKinds.holdsAnswers());
    }

    @Test
    void aKindIsAskedOncePerChunk() {
        Mod mod = mod();
        mod.denies = (x, kind) -> kind == Kind.DUNGEON;
        WorldGenLevel level = level(false);
        DeniedKinds.decorating(level, 2, 3, () -> {
            assertFalse(DeniedKinds.asked(mod, level, 2, 3, Kind.DUNGEON)); // no feature asked yet: the population events would post it
            assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3));
            assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3)); // the deep monster rooms
            assertTrue(DeniedKinds.allow(Kind.ICE, level, 2, 3));
            assertTrue(DeniedKinds.asked(mod, level, 2, 3, Kind.DUNGEON));
        });
        assertEquals(List.of("DUNGEON 2,3", "ICE 2,3"), mod.posts);
        DeniedKinds.decorating(level, 4, 3, () -> assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 4, 3)));
        assertEquals("DUNGEON 4,3", mod.posts.get(2));
    }

    /** Both hosted versions hear the kind; one denial is enough. */
    @Test
    void everyVersionIsAsked() {
        Mod first = mod(), second = mod();
        first.denies = (x, kind) -> true;
        WorldGenLevel level = level(false);
        DeniedKinds.decorating(level, 2, 3, () -> assertFalse(DeniedKinds.allow(Kind.ICE, level, 2, 3)));
        assertEquals(List.of("ICE 2,3"), first.posts);
        assertEquals(List.of("ICE 2,3"), second.posts);
    }

    @Test
    void theAnswersEndWithTheDecorationAlsoWhenItThrows() {
        Mod mod = mod();
        mod.denies = (x, kind) -> true;
        WorldGenLevel level = level(false);
        assertThrows(IllegalStateException.class, () -> DeniedKinds.decorating(level, 2, 3, () -> {
            assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3));
            throw new IllegalStateException();
        }));
        assertFalse(DeniedKinds.holdsAnswers());
        assertTrue(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3)); // outside a decoration nothing is asked
        assertEquals(1, mod.posts.size());
    }

    @Test
    void aChunkDecoratedFromWithinAnotherHasItsOwnAnswers() {
        Mod mod = mod();
        mod.denies = (x, kind) -> x == 2;
        WorldGenLevel level = level(false);
        DeniedKinds.decorating(level, 2, 3, () -> {
            assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3));
            DeniedKinds.decorating(level, 9, 9, () -> assertTrue(DeniedKinds.allow(Kind.DUNGEON, level, 9, 9)));
            assertFalse(DeniedKinds.allow(Kind.DUNGEON, level, 2, 3));
        });
        assertEquals(List.of("DUNGEON 2,3", "DUNGEON 9,9"), mod.posts);
    }

    @Test
    void aFailingHandlerHasNotDeniedAndIsNotAskedAgain() {
        Mod mod = mod();
        mod.denies = (x, kind) -> {
            throw new IllegalStateException("test");
        };
        WorldGenLevel level = level(false);
        DeniedKinds.decorating(level, 2, 3, () -> {
            assertTrue(DeniedKinds.allow(Kind.ICE, level, 2, 3));
            assertTrue(DeniedKinds.allow(Kind.ICE, level, 2, 3));
            assertTrue(DeniedKinds.asked(mod, level, 2, 3, Kind.ICE));
        });
        assertEquals(1, mod.posts.size());
    }

    /** C2ME decorates several chunks at once: eight are open at the same time here, every second one denied. */
    @Test
    void chunksDecoratedInParallelDoNotShareAnswers() throws Exception {
        Mod mod = mod();
        mod.denies = (x, kind) -> x % 2 == 0;
        WorldGenLevel level = level(false);
        var barrier = new CyclicBarrier(8);
        var pool = Executors.newFixedThreadPool(8);
        try {
            var results = new ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 8; i++) {
                int x = i;
                results.add(pool.submit(() -> {
                    boolean[] allowed = new boolean[1];
                    DeniedKinds.decorating(level, x, 0, () -> {
                        DeniedKinds.allow(Kind.DUNGEON, level, x, 0);
                        try {
                            barrier.await(20, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        allowed[0] = DeniedKinds.allow(Kind.DUNGEON, level, x, 0);
                    });
                    return allowed[0] && !DeniedKinds.holdsAnswers();
                }));
            }
            for (int i = 0; i < 8; i++) assertEquals(i % 2 == 1, results.get(i).get(30, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
        assertEquals(8, mod.posts.size());
    }

    /** Two kinds that share an event ask once and get the one answer. */
    @Test
    void kindsOfOneEventShareItsAnswer() {
        Mod mod = mod();
        mod.denies = (x, kind) -> true;
        WorldGenLevel level = level(false);
        DeniedKinds.decorating(level, 2, 3, () -> {
            assertFalse(DeniedKinds.allow(Kind.SPRING_WATER, level, 2, 3));
            assertFalse(DeniedKinds.allow(Kind.SPRING_LAVA, level, 2, 3));
        });
        assertEquals(List.of("SPRING_WATER 2,3"), mod.posts);
    }

    @Test
    void onlyVanillasFeaturesAreKinds() {
        assertEquals(Kind.DUNGEON, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:monster_room")));
        assertEquals(Kind.DUNGEON, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:monster_room_deep")));
        assertEquals(Kind.ICE, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:freeze_top_layer")));
        assertEquals(Kind.FLOWERS, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:flower_default")));
        assertEquals(Kind.SPRING_LAVA, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:spring_lava_frozen")));
        assertEquals(Kind.NETHER_LAVA, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:spring_open")));
        assertEquals(Kind.FIRE, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:patch_soul_fire")));
        assertEquals(Kind.GLOWSTONE, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:glowstone_extra")));
        assertEquals(Kind.NETHER_MAGMA, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:ore_magma")));
        assertEquals(Kind.NETHER_LAVA2, DeniedKinds.kindOf(ResourceLocation.parse("minecraft:spring_closed_double")));
        assertNull(DeniedKinds.kindOf(ResourceLocation.parse("minecraft:ore_diamond")));
        assertNull(DeniedKinds.kindOf(ResourceLocation.parse("othermod:monster_room")));
    }
}
