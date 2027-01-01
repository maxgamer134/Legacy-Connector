package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** A 1.12.2 coremod's hook in EntityRenderer.renderWorldPass, between the sky and the terrain. */
public class SkyDrawnPlace1122Test {
    static int told;

    public static void hook() {
        told++;
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theHookIsToldOnceAFrame() throws Exception {
        told = 0;
        CoremodSitesRender1122b.skyDrawn();
        assertEquals(0, told, "no coremod hooks the place");
        EnchantmentLevelLoop1122Test.with(SkyDrawnPlace1122Test.class, CoremodSitesRender1122b.SKY_DRAWN, "hook", "()V", new Class<?>[0], () -> {
            CoremodSitesRender1122b.skyDrawn();
            assertEquals(1, told);
            CoremodSitesRender1122b.skyDrawn();
            assertEquals(2, told);
        });
        CoremodSitesRender1122b.skyDrawn();
        assertEquals(2, told, "the hook is gone again");
    }

    @Test
    void thePlaceHasTheNameTheLoaderGivesIt() throws Exception {
        var keys = CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        // as listed from the transformer that hooks the "prepareterrain" section
        assertTrue(List.of((String[]) keys.get(CoremodSitesRender1122b.SKY_DRAWN)).contains("net/minecraft/client/renderer/EntityRenderer.func_175068_a(IFJ)V"
                + "#after:invokevirtual net/minecraft/profiler/Profiler.func_76318_c(Ljava/lang/String;)V"));
    }
}
