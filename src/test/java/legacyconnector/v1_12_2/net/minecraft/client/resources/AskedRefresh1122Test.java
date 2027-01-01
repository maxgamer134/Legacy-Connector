package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Minecraft.refreshResources} had told every listener when it returned. */
class AskedRefresh1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theListenersAreToldBeforeTheCallReturns() throws Exception {
        var thread = RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        Object before = thread.get(null);
        thread.set(null, Thread.currentThread());
        try {
            var manager = new SimpleReloadableResourceManager();
            int[] told = {0};
            manager.registerReloadListener(m -> told[0]++);
            assertEquals(1, told[0], "when it registers");
            manager.mcc$asked();
            assertEquals(2, told[0]);
            manager.mcc$reloaded();
            assertEquals(3, told[0]);
        } finally {
            thread.set(null, before);
        }
    }
}
