package legacyconnector.v1_7_10.net.minecraft.world.biome;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Two chunks decorated at once with 1.7.10's one generator of tall plants. */
class ParallelPlants1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theSharedPlantGeneratorPlacesWhatItsThreadChose() throws Exception {
        var chosen = WorldGenDoublePlant.class.getDeclaredMethod("mcc$chosen");
        chosen.setAccessible(true);
        var barrier = new CyclicBarrier(2);
        Map<Integer, Object> placed = new ConcurrentHashMap<>();
        Thread[] threads = new Thread[2];
        for (int i = 0; i < 2; i++) {
            int type = i == 0 ? 4 : 3;
            threads[i] = new Thread(() -> {
                try {
                    BiomeGenBase.genTallFlowers.func_150548_a(type);
                    barrier.await(20, TimeUnit.SECONDS);
                    placed.put(type, chosen.invoke(BiomeGenBase.genTallFlowers));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) t.join(20_000);
        assertEquals(Map.of(4, 4, 3, 3), placed);
    }
}
