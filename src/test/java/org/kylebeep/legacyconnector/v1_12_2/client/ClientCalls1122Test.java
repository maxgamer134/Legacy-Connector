package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.concurrent.ConcurrentLinkedQueue;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_12_2.net.minecraft.util.FrameTimer;
import net.minecraft.util.thread.BlockableEventLoop;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** Calls of 1.12.2 client mods that had no effect or a fixed answer: reading the options again, the frame times, whether a skin is known. */
class ClientCalls1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        var paths = net.neoforged.fml.loading.FMLPaths.GAMEDIR;
        if (paths.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(java.nio.file.Path.of("build", "tmp", "client-calls").toAbsolutePath());
    }

    @Test
    void theOptionsAreReadAgainOnceTheClientIsThere() throws Exception {
        try (var game = new RunningGame()) {
            Allocated.set(game.minecraft, BlockableEventLoop.class, "pendingRunnables", new ConcurrentLinkedQueue<Runnable>());
            Allocated.of(GameSettings.class).loadOptions();
            assertEquals(1, game.minecraft.getPendingTasksCount(), "a call while mods load waits for the client thread");
        }
    }

    @Test
    void theFrameTimesAreTheClientsOwn() throws Exception {
        var client = Allocated.of(Minecraft.class);
        var times = new FrameTimer();
        Allocated.set(client, Minecraft.class, "frameTimer", times);
        assertSame(times, Minecraft.class.getMethod("getFrameTimer").invoke(client));
    }

    @Test
    void aPlayerOutsideTheTabListHasNoSkin() throws Exception {
        try (var game = new RunningGame()) {
            AbstractClientPlayer player = Allocated.of(EntityPlayerSP.class);
            assertFalse(player.hasSkin());
        }
    }
}
