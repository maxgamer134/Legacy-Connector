package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** The 1.7.10 ore dictionary with two threads at it: IC2 asked for ores in its init while another mod's thread listed every item's names. */
class OreDictionaryThreadsTest {
    private int namesBefore;

    @BeforeAll
    static void bootstrap() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    private static Object table(String name) throws ReflectiveOperationException {
        var f = OreDictionary.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @BeforeEach
    void count() throws ReflectiveOperationException {
        namesBefore = OreDictionary.getOreNames().length;
    }

    /** The names go again: other tests of this process list the dictionary. */
    @AfterEach
    void forget() throws ReflectiveOperationException {
        for (String list : new String[] {"idToName", "idToStack", "idToStackUn", "registeredCount"}) {
            List<?> l = (List<?>) table(list);
            l.subList(Math.min(namesBefore, l.size()), l.size()).clear();
        }
        ((Map<?, ?>) table("nameToId")).values().removeIf(id -> (Integer) id >= namesBefore);
        ((Map<?, ?>) table("itemToIds")).values().forEach(ids -> ((Set<?>) ids).removeIf(id -> (Integer) id >= namesBefore));
        for (Object metas : ((Map<?, ?>) table("byItem")).values())
            for (Object ids : ((Map<?, ?>) metas).values()) ((List<?>) ids).removeIf(id -> (Integer) id >= namesBefore);
        for (Object ids : ((Map<?, ?>) table("stackToId")).values()) ((List<?>) ids).removeIf(id -> (Integer) id >= namesBefore);
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10"); // what was asked is looked up again
    }

    private interface Work {
        void run() throws Exception;
    }

    private static void together(Work a, Work b) throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?>[] both = new Future<?>[2];
            Work[] work = {a, b};
            for (int i = 0; i < 2; i++) {
                Work w = work[i];
                both[i] = pool.submit(() -> {
                    start.await();
                    w.run();
                    return null;
                });
            }
            for (Future<?> f : both) f.get(60, TimeUnit.SECONDS);
        }
    }

    @Test
    void namesMadeByTwoThreadsKeepTheirNumbers() throws Exception {
        int n = 20000;
        int[][] ids = new int[2][n];
        together(() -> {
            for (int i = 0; i < n; i++) ids[0][i] = OreDictionary.getOreID("threadsTestA" + i);
        }, () -> {
            for (int i = 0; i < n; i++) ids[1][i] = OreDictionary.getOreID("threadsTestB" + i);
        });
        Set<Integer> all = new HashSet<>();
        for (int t = 0; t < 2; t++) for (int i = 0; i < n; i++) {
            String name = "threadsTest" + (t == 0 ? "A" : "B") + i;
            assertTrue(all.add(ids[t][i]), name + " shares its number");
            assertEquals(name, OreDictionary.getOreName(ids[t][i]));
            assertEquals(ids[t][i], OreDictionary.getOreID(name));
        }
        assertEquals(((List<?>) table("idToName")).size(), ((List<?>) table("idToStack")).size());
    }

    @Test
    void oneThreadAsksWhileAnotherRegisters() throws Exception {
        int n = 3000;
        ItemStack stick = new ItemStack(Items.stick);
        int wood = OreDictionary.getOreID("stickWood");
        together(() -> {
            for (int i = 0; i < n; i++) OreDictionary.registerOre("threadsTestR" + i, new ItemStack(Items.stick));
        }, () -> {
            for (int i = 0; i < n; i++) {
                assertTrue(OreDictionary.getOres("threadsTestR" + i).size() <= 1);
                if (i % 4 == 0) assertTrue(IntStream.of(OreDictionary.getOreIDs(stick)).anyMatch(id -> id == wood));
                if (i % 7 == 0) OreDictionary.rebakeMap();
                if (i % 50 == 0) assertTrue(OreDictionary.mcc$registrations().containsKey("stickWood"));
            }
        });
        Set<Integer> names = new HashSet<>();
        for (int id : OreDictionary.getOreIDs(stick)) names.add(id);
        for (int i = 0; i < n; i++) {
            assertEquals(1, OreDictionary.mcc$registrations("threadsTestR" + i).size());
            assertTrue(names.contains(OreDictionary.getOreID("threadsTestR" + i)), "threadsTestR" + i);
        }
    }
}
