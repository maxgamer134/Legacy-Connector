package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The old biomes' own ground in the game's land. */
class OldGroundTest {
    @Test
    void aBiomeLookupAsksForItsOwnPlaceOnly() {
        var asked = new java.util.concurrent.atomic.AtomicInteger();
        var ground = new OldGround(1, false, (x, z) -> {
            asked.incrementAndGet();
            return x < 0 ? HILLS : OldGround.Place.LAND;
        });
        var settings = game.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        var noises = game.lookupOrThrow(Registries.NOISE);
        var own = net.minecraft.world.level.levelgen.RandomState.create(settings, noises, 1).sampler().depth();
        var exact = net.minecraft.world.level.levelgen.RandomState.create(
                OldGround.wire(settings, game.lookupOrThrow(Registries.DENSITY_FUNCTION), ground), noises, 1).sampler().depth();
        var quick = OldGround.forLookups(exact);
        assertEquals(own, OldGround.forLookups(own), "a world without old ground keeps its depth");
        var inside = new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(-4000, 64, 40);
        var outside = new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(4000, 64, 40);
        asked.set(0);
        double hills = quick.compute(inside);
        assertEquals(1, asked.get());
        assertEquals(exact.compute(inside), hills, 1e-9, "the same inside a biome");
        assertEquals(own.compute(outside), quick.compute(outside), 1e-9);
        org.junit.jupiter.api.Assertions.assertNotEquals(own.compute(inside), hills, 1e-3);
    }

    @Test
    void aLoneLookupReadsNoMoreThanItsMean() {
        var asked = new java.util.concurrent.atomic.AtomicInteger();
        var ground = new OldGround(1, false, (x, z) -> {
            asked.incrementAndGet();
            return x < 3 ? HILLS : OldGround.Place.LAND;
        });
        ground.at(1000, 1000);
        assertEquals(25, asked.get());
        ground.at(1000, 1000);
        assertEquals(25, asked.get(), "asked once");
        asked.set(0);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) ground.at(x, z);
        assertEquals(20 * 20, asked.get(), "neighbours share their places");
    }

    private static final OldGround.Place SWAMP = new OldGround.Place(-0.2F, 0.1F), HILLS = new OldGround.Place(1.1F, 0.5F);
    private static HolderLookup.Provider game;

    @BeforeAll
    static void game() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        game = VanillaRegistries.createLookup();
    }

    /** An old biome west of x = 0, the game's land east of it, a river from x = -40 to -36. */
    private static OldGround ground(OldGround.Place place) {
        return new OldGround(1, false, (x, z) -> x >= 0 ? OldGround.Place.LAND : x >= -40 && x < -36 ? OldGround.Place.LAND : place);
    }

    /** The mean y of a ground's surface far from the border. */
    private static double surface(OldGround ground) {
        double sum = 0;
        for (int i = 0; i < 400; i++) sum += ground.at(-1000 - i * 7, i * 13).land().offset() * 128 + 128;
        return sum / 400;
    }

    @Test
    void theOldNumbersMakeTheHeightAndTheRelief() {
        // 1.7.10: y 68 + 32 * ((height * 4 - 1) / 8 + noise) * 8.5 / 8, the noise a little below 0
        assertEquals(68 + 34 * -0.225, surface(ground(SWAMP)), 3);
        assertEquals(68 + 34 * 0.425, surface(ground(HILLS)), 3);
        assertEquals(0.75 / 0.19, ground(SWAMP).at(-1000, 0).land().factor(), 0.001);
        assertEquals(0.75 / 0.55, ground(HILLS).at(-1000, 0).land().factor(), 0.001);
    }

    /** At a border the two lands meet as two biomes did: over two quarts to each side, and no further. */
    @Test
    void theBorderIsTheOldGenerators() {
        var ground = ground(HILLS);
        assertNull(ground.at(2, 3));
        assertNotNull(ground.at(-3, 3).land(), "nothing but hills in reach");
        double last = 1;
        for (int x = -3; x < 2; x++) {
            double old = ground.at(x, 3).with(-0.4, 5).old();
            assertTrue(x == -3 || old < last, "at " + x);
            last = old;
        }
        // low land beside hills counts more: 1 / (h + 2), and the higher one half
        double low = 0, high = 0;
        for (int k = 0; k < 25; k++) {
            double near = 10 / Math.sqrt((k % 5 - 2) * (k % 5 - 2) + (k / 5 - 2) * (k / 5 - 2) + 0.2);
            if (k % 5 < 2) high += near / (1.1F + 2) / 2;
            else low += near / (-0.2F + 2);
        }
        var two = new OldGround(1, false, (x, z) -> x < 0 ? HILLS : SWAMP);
        double offset = two.at(0, 3).land().offset(), swamp = new OldGround(1, false, (x, z) -> SWAMP).at(0, 3).land().offset(), all = new OldGround(1, false, (x, z) -> HILLS).at(0, 3).land().offset();
        assertEquals((low * swamp + high * all) / (low + high), offset, 1e-6);
        // the game's land instead of that swamp, just as high and as flat, gives the same
        var mixed = new OldGround(1, false, (x, z) -> x < 0 ? HILLS : OldGround.Place.LAND).at(0, 3).with(swamp, 0.75 / 0.19);
        assertEquals(offset, mixed.offset(), 1e-6);
        assertEquals(two.at(0, 3).land().factor(), mixed.factor(), 1e-6);
    }

    /** The parts of a tile do not depend on which tile was asked for first. */
    @Test
    void theOrderOfAskingDoesNotMatter() {
        var one = ground(SWAMP);
        var two = ground(SWAMP);
        one.at(-70, 5);
        for (int x = 20; x > -80; x--) two.at(x, 5);
        for (int x = -80; x < 2; x++) assertEquals(one.at(x, 5) == null ? null : one.at(x, 5).with(0, 5), two.at(x, 5) == null ? null : two.at(x, 5).with(0, 5));
    }

    private static double density(NoiseGeneratorSettings settings, int x, int y) {
        return RandomState.create(settings, game.lookupOrThrow(Registries.NOISE), 1).router().finalDensity().compute(new DensityFunction.SinglePointContext(x, y, 0));
    }

    @Test
    void theGamesLandTakesIt() {
        var noise = game.lookupOrThrow(Registries.NOISE_SETTINGS);
        var functions = game.lookupOrThrow(Registries.DENSITY_FUNCTION);
        for (var key : new ResourceKey[] {NoiseGeneratorSettings.OVERWORLD, NoiseGeneratorSettings.LARGE_BIOMES, NoiseGeneratorSettings.AMPLIFIED}) {
            @SuppressWarnings("unchecked")
            var own = noise.getOrThrow((ResourceKey<NoiseGeneratorSettings>) key).value();
            assertEquals(key == NoiseGeneratorSettings.AMPLIFIED, OldGround.amplified(own, functions));
            var shaped = OldGround.wire(own, functions, ground(HILLS));
            assertNotNull(shaped, "" + key);
            for (int y = 40; y < 120; y += 8) for (int x : new int[] {8, 12, 4000}) assertEquals(density(own, x, y), density(shaped, x, y), "the game's own land at " + x + " " + y);
            assertTrue(density(shaped, -4000, 50) > 0 || density(shaped, -4100, 50) > 0, "rock under the hills");
            assertTrue(density(shaped, -4000, 200) < 0, "air over the hills");
        }
        assertNull(OldGround.wire(noise.getOrThrow(NoiseGeneratorSettings.NETHER).value(), functions, ground(HILLS)));
    }

    /** Beside chunks from before 1.18 the game takes its own land back by blend_alpha, which each chunk puts in for the function of that name. */
    @Test
    void besideLandFromBefore118ItIsTheGamesOwn() {
        var own = game.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        var shaped = OldGround.wire(own, game.lookupOrThrow(Registries.DENSITY_FUNCTION), ground(HILLS));
        var noises = game.lookupOrThrow(Registries.NOISE);
        for (double alpha : new double[] {0, 0.5, 1}) {
            DensityFunction.Visitor chunk = f -> f == DensityFunctions.blendAlpha() ? DensityFunctions.constant(alpha) : f;
            var before = RandomState.create(own, noises, 1).router().depth().mapAll(chunk);
            var after = RandomState.create(shaped, noises, 1).router().depth().mapAll(chunk);
            var at = new DensityFunction.SinglePointContext(-4000, 64, 0);
            double apart = Math.abs(after.compute(at) - before.compute(at));
            if (alpha == 0) assertEquals(0, apart, 1e-9);
            else assertTrue(apart > 1e-3, "at " + alpha);
        }
    }

    /** A data pack without one of the functions, or with two that are alike, has land of its own. */
    @Test
    void aPackWithoutTheFunctionsKeepsItsLand() {
        var own = game.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        var functions = game.lookupOrThrow(Registries.DENSITY_FUNCTION);
        for (String without : new String[] {"overworld/offset", "overworld/factor"}) assertNull(OldGround.wire(own, with(functions, without, null), ground(HILLS)), without);
        assertNotNull(OldGround.wire(own, with(functions, "overworld/jaggedness", null), ground(HILLS)));
        var offset = functions.getOrThrow(ResourceKey.create(Registries.DENSITY_FUNCTION, net.minecraft.resources.Identifier.withDefaultNamespace("overworld/offset")));
        assertNull(OldGround.wire(own, with(functions, "overworld/factor", offset), ground(HILLS)));
    }

    /** The functions with another one, or none, under a name. */
    private static HolderGetter<DensityFunction> with(HolderGetter<DensityFunction> functions, String name, Holder.Reference<DensityFunction> other) {
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<DensityFunction>> get(ResourceKey<DensityFunction> key) {
                return key.identifier().getPath().equals(name) ? Optional.ofNullable(other) : functions.get(key);
            }

            @Override
            public Optional<HolderSet.Named<DensityFunction>> get(TagKey<DensityFunction> tag) {
                return functions.get(tag);
            }
        };
    }
}
