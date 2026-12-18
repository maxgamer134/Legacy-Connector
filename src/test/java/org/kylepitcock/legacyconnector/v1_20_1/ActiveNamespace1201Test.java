package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.neoforged.fml.ModLoadingContext;
import org.junit.jupiter.api.Test;

/**
 * Outside FML's loading threads a 1.20.1 mod's {@code getActiveNamespace()} answers {@code minecraft}, as Forge did: mods test it to tell whether
 * mod loading still runs (Moonlight skipped its runtime resource packs for good when the render thread was answered with the calling mod).
 */
class ActiveNamespace1201Test {

    private static String namespaceOn(String threadName) throws InterruptedException {
        AtomicReference<String> out = new AtomicReference<>();
        Thread t = new Thread(() -> out.set(FMLJavaModLoadingContext.activeNamespace(ModLoadingContext.get())), threadName);
        t.start();
        t.join();
        return out.get();
    }

    @Test
    void renderAndServerThreadsAnswerMinecraftWithNoActiveMod() throws InterruptedException {
        assertEquals("minecraft", namespaceOn("Render thread"));
        assertEquals("minecraft", namespaceOn("Server thread"));
    }

    @Test
    void onlyFmlLoadingThreadsUseTheCallingModFallback() {
        assertTrue(FMLJavaModLoadingContext.onModLoadingThread(new Thread(() -> { }, "modloading-worker-3")));
        assertTrue(FMLJavaModLoadingContext.onModLoadingThread(new Thread(() -> { }, "modloading-sync-worker")));
        assertFalse(FMLJavaModLoadingContext.onModLoadingThread(new Thread(() -> { }, "Render thread")));
        assertFalse(FMLJavaModLoadingContext.onModLoadingThread(new Thread(() -> { }, "Worker-ResourceReload-4")));
    }
}
