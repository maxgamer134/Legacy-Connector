package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/** Late registrations from mods constructed in parallel: every entry lands, nothing throws, and the registry ends frozen. */
class RegisterLateParallel1201Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void parallelLateRegistrationsAllLand() throws Exception {
        ResourceKey<net.minecraft.core.Registry<String>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("lctest", "late_parallel"));
        MappedRegistry<String> registry = new MappedRegistry<>(key, Lifecycle.stable());
        registry.freeze();
        int threads = 8;
        int each = 300;
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<Throwable> errors = new ConcurrentLinkedQueue<>();
        List<Thread> workers = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            int id = t;
            Thread w = new Thread(() -> {
                try {
                    start.await();
                    for (int i = 0; i < each; i++) MiscCompat.registerLate(registry, Identifier.fromNamespaceAndPath("m" + id, "e" + i), "v" + id + "_" + i);
                } catch (Throwable e) {
                    errors.add(e);
                }
            });
            w.start();
            workers.add(w);
        }
        start.countDown();
        for (Thread w : workers) w.join();
        assertTrue(errors.isEmpty(), () -> "errors: " + errors);
        assertEquals(threads * each, registry.size());
        assertEquals("v3_7", registry.getValue(Identifier.fromNamespaceAndPath("m3", "e7")));
        assertTrue(registry.frozen);
    }
}
