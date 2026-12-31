package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;

/** The numbers each legacy generator starts a chunk with: FML 1.6.4 to 1.7.10 set the seed before each one, 1.2.5 to 1.5.2 before the first one only. */
@ExtendWith(NumberTablesReset.class)
class GeneratorSeeds1710Test {
    /** The first number of each run, by generator. */
    private static final class Drawn {
        final List<IWorldGenerator> generators = new ArrayList<>();
        final List<List<Long>> numbers = new ArrayList<>();

        /** A generator whose class belongs to a mod of that version; null: a 1.7.10 mod. */
        IWorldGenerator add(String version) {
            var loader = new ClassLoader(GeneratorSeeds1710Test.class.getClassLoader()) {};
            if (version != null) Ids.leave(Ids.enter(version, loader));
            var own = new ArrayList<Long>();
            var made = (IWorldGenerator) Proxy.newProxyInstance(loader, new Class<?>[] {IWorldGenerator.class}, (proxy, method, args) -> switch (method.getName()) {
                case "generate" -> own.add(((Random) args[0]).nextLong()) ? null : null;
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "generator " + numbers.indexOf(own);
            });
            generators.add(made);
            numbers.add(own);
            WorldGenBridge.register(made, 0);
            return made;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Class<?> owner) throws ReflectiveOperationException {
        var f = owner.getDeclaredField("GENERATORS");
        f.setAccessible(true);
        return (List<Object>) f.get(null);
    }

    @Test
    void upTo152OnlyTheFirstGeneratorStartsFromTheChunksSeed() throws Exception {
        GameForTests.boot();
        var normal = new ArrayList<>(list(WorldGenBridge.class));
        var deep = new ArrayList<>(list(DeepLayer1710.class));
        list(WorldGenBridge.class).clear();
        list(DeepLayer1710.class).clear();
        var drawn = new Drawn();
        try {
            for (String version : new String[] {null, "1.4.7", "1.6.4", "1.4.7", "1.5.2", "1.6.4", null}) drawn.add(version);
            var region = GenRegionForTests.modernHeights();
            WorldGenBridge.decorateModDimension(region, 0, 0, null);
            var first = drawn.numbers.stream().map(l -> l.get(0)).toList();
            long chunk = new Random(DeepLayer1710.chunkSeed(region.getSeed(), 0, 0)).nextLong();
            assertEquals(List.of(true, true, true, false, false, true, true), first.stream().map(n -> n == chunk).toList(), "who starts from the chunk's seed");
            assertEquals(3, new HashSet<>(first).size(), "the others each have their own numbers");
            // the pass for the land below y 0 is one more run of the same mods: never the numbers of another one either
            var below = drawn.numbers.stream().filter(l -> l.size() > 1).map(l -> l.get(1)).toList();
            assertEquals(drawn.numbers.size(), below.size());
            assertEquals(List.of(true, true, true, false, false, true, true), below.stream().map(n -> n.equals(below.get(0))).toList());
            assertEquals(3, new HashSet<>(below).size());
            // run as a placed feature of its own, a generator starts as it does here
            var one = WorldGenBridge.class.getDeclaredMethod("generateOne", net.minecraft.world.level.WorldGenLevel.class, int.class, int.class, Class.forName(WorldGenBridge.class.getName() + "$Entry"));
            one.setAccessible(true);
            for (Object e : list(WorldGenBridge.class)) one.invoke(null, region, 0, 0, e);
            assertEquals(first, drawn.numbers.stream().map(l -> l.get(l.size() - 1)).toList());
        } finally {
            list(WorldGenBridge.class).clear();
            list(WorldGenBridge.class).addAll(normal);
            list(DeepLayer1710.class).clear();
            list(DeepLayer1710.class).addAll(deep);
            var lines = WorldGenBridge.class.getDeclaredField("lines");
            lines.setAccessible(true);
            lines.set(null, null);
        }
    }
}
