package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import org.junit.jupiter.api.Test;

/** Only an item that a 1.8 mod's own class draws is moved to 1.8's size: one of a newer mod, or of the layer's own renderers, stays as it is. */
class ItemDraws18CallerTest {
    private static class Pedestal {}

    private static int drawnBy(String version, Class<?>... frames) {
        List<Class<?>> all = Arrays.asList(frames);
        return ItemDraws18.caller(all.iterator(), c -> c == Pedestal.class ? version : "");
    }

    @Test
    void aModOf18CallsRenderItem() {
        for (String version : new String[] {"1.8", "1.8.8", "1.8.9"}) {
            assertEquals(1, drawnBy(version, ItemDraws18.class, RenderItem.class, RenderItem.class, Pedestal.class));
            assertEquals(2, drawnBy(version, ItemDraws18.class, RenderItem.class, ItemRenderer.class, Pedestal.class));
        }
    }

    @Test
    void newerModsKeepTheirSize() {
        for (String version : new String[] {"1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", ""}) {
            assertEquals(0, drawnBy(version, ItemDraws18.class, RenderItem.class, Pedestal.class), version);
            assertEquals(0, drawnBy(version, ItemDraws18.class, RenderItem.class, ItemRenderer.class, Pedestal.class), version);
        }
    }

    @Test
    void theLayersOwnRenderersKeepTheirs() {
        assertEquals(0, drawnBy("1.8.9", ItemDraws18.class, RenderItem.class, LayerHeldItem.class, Pedestal.class), "a mob of a 1.8 mod drawn by the old held item layer");
        assertEquals(0, drawnBy("1.8.9", ItemDraws18.class, RenderItem.class));
    }
}
