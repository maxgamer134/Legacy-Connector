package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeDecorator;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFlowers;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;

/** What a biome that sets nothing had up to 1.6.4 and has in 1.7.10 (BiomeGenBase, BiomeDecorator of both). */
@ExtendWith(NumberTablesReset.class)
class OldBiomeDefaultsTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static BiomeGenBase of(String version, String name) throws Exception {
        if (version == null) return (BiomeGenBase) Class.forName("testmod1710.OldBiomes$" + name).getConstructor().newInstance();
        var loader = new ClassLoader(OldBiomeDefaultsTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (!n.startsWith("testmod1710.OldBiomes")) return super.loadClass(n, resolve);
                Class<?> known = findLoadedClass(n);
                if (known != null) return known;
                try (var in = getParent().getResourceAsStream(n.replace('.', '/') + ".class")) {
                    byte[] code = in.readAllBytes();
                    return defineClass(n, code, 0, code.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(n, e);
                }
            }
        };
        Ids.leave(Ids.enter(version, loader));
        return (BiomeGenBase) loader.loadClass("testmod1710.OldBiomes$" + name).getConstructor().newInstance();
    }

    @Test
    void theHillsOfABiomeThatSetsNoHeight() throws Exception {
        for (String version : new String[] {"1.4.7", "1.5.2", "1.6.4"}) assertEquals(0.3F, of(version, "Plain").heightVariation, version);
        assertEquals(0.2F, of(null, "Plain").heightVariation);
        assertEquals(0.7F, of("1.6.4", "Hilly").heightVariation);
    }

    private static final class Counted extends WorldGenerator {
        int calls;

        @Override
        public boolean generate(World world, Random random, int x, int y, int z) {
            calls++;
            return true;
        }
    }

    private static final class CountedFlowers extends WorldGenFlowers {
        int calls;

        CountedFlowers(Block block) {
            super(block);
        }

        @Override
        public boolean generate(World world, Random random, int x, int y, int z) {
            calls++;
            assertTrue(y >= 0 && y < 128, "height " + y);
            return true;
        }
    }

    private static Object put(BiomeDecorator in, String field, Object value) throws Exception {
        var f = BiomeDecorator.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(in, value);
        return value;
    }

    private static void run(BiomeDecorator decorator, String pass, BiomeGenBase biome) throws Exception {
        var m = Arrays.stream(BiomeDecorator.class.getDeclaredMethods()).filter(x -> x.getName().equals(pass)).findFirst().orElseThrow();
        m.setAccessible(true);
        m.invoke(decorator, World.mcc$wrap(GenRegionForTests.readable()), new Random(5), 0, 0, biome);
    }

    /** Sand 1 and 3, clay 1: before 1.7 four rounds of sand, in 1.7.10 three and one of gravel. */
    @Test
    void theThirdDiscIsSandBefore17() throws Exception {
        for (String version : new String[] {"1.4.7", "1.6.4", null}) {
            var biome = of(version, "Plain");
            var sand = (Counted) put(biome.theBiomeDecorator, "sandGen", new Counted());
            var gravel = (Counted) put(biome.theBiomeDecorator, "gravelAsSandGen", new Counted());
            var clay = (Counted) put(biome.theBiomeDecorator, "clayGen", new Counted());
            run(biome.theBiomeDecorator, "sandAndClay", biome);
            assertEquals(version == null ? List.of(3, 1, 1) : List.of(4, 0, 1), List.of(sand.calls, gravel.calls, clay.calls), "" + version);
        }
    }

    /** Before 1.7 every round made dandelions, one in four poppies as well. */
    @Test
    void everyRoundOfFlowersMakesDandelionsBefore17() throws Exception {
        var biome = of("1.6.4", "Plain");
        biome.theBiomeDecorator.flowersPerChunk = 400;
        var yellow = (CountedFlowers) put(biome.theBiomeDecorator, "yellowFlowerGen", new CountedFlowers(Blocks.yellow_flower));
        var red = (CountedFlowers) put(biome.theBiomeDecorator, "mcc$redFlowerGen", new CountedFlowers(Blocks.red_flower));
        run(biome.theBiomeDecorator, "flowers", biome);
        assertEquals(400, yellow.calls);
        assertTrue(red.calls > 70 && red.calls < 130, "100 of 400 on average: " + red.calls);
    }
}
