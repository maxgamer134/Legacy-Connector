package legacyconnector.v1_12_2.net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ColorHandlerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2's hooks at the end of {@code BlockColors.init} and {@code ItemColors.init}: called by a mod with colours of its own, they post the events. */
class ColorHooks1122Test {
    public static class Listener {
        final List<Object> seen = new ArrayList<>();

        @SubscribeEvent
        public void blocks(ColorHandlerEvent.Block event) {
            seen.add(event.getBlockColors());
        }

        @SubscribeEvent
        public void items(ColorHandlerEvent.Item event) {
            seen.add(event.getItemColors());
            seen.add(event.getBlockColors());
        }
    }

    @Test
    void theColoursOfTheCallerReachEveryListener() {
        var listener = new Listener();
        var blocks = new BlockColors();
        var items = new ItemColors(blocks);
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            ForgeHooksClient.onBlockColorsInit(blocks);
            assertEquals(1, listener.seen.size());
            assertSame(blocks, listener.seen.get(0));
            ForgeHooksClient.onItemColorsInit(items, blocks);
            assertEquals(3, listener.seen.size());
            assertSame(items, listener.seen.get(1));
            assertSame(blocks, listener.seen.get(2));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }
}
