package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IFMLSidedHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderHandEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldLastEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.junit.jupiter.api.Test;

/** The places of Forge 1.7.10's client that a mod's own camera or title screen calls (read from Forge 10.13.4.1614's bytecode). */
class RenderHooks1710Test {
    public static final class Listener {
        final List<String> seen = new ArrayList<>();
        boolean hides;

        @SubscribeEvent
        public void hand(RenderHandEvent event) {
            seen.add("hand " + event.partialTicks + " " + event.renderPass);
            event.setCanceled(hides);
        }

        @SubscribeEvent
        public void last(RenderWorldLastEvent event) {
            seen.add("last " + event.partialTicks);
        }
    }

    @Test
    void modsAreAskedAboutTheHandAndToldOfTheEndOfTheWorldPass() {
        Listener listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertFalse(ForgeHooksClient.renderFirstPersonHand(null, 0.5f, 2));
            listener.hides = true;
            assertTrue(ForgeHooksClient.renderFirstPersonHand(null, 0.25f, 0), "a handler hid the hand");
            ForgeHooksClient.dispatchRenderLast(null, 0.75f);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of("hand 0.5 2", "hand 0.25 0", "last 0.75"), listener.seen);
    }

    /** Without OptiFine Forge added no line of its own; DummyCore's title screen adds the list to its texts. */
    @Test
    void theSidedHandlerHasNoBrandingLines() {
        IFMLSidedHandler handler = () -> null;
        assertEquals(List.of(), handler.getAdditionalBrandingInformation());
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.IFMLSidedHandler newer = () -> null;
        assertEquals(List.of(), newer.getAdditionalBrandingInformation());
    }
}
