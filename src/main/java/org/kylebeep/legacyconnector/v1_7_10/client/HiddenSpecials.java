package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/**
 * What the handlers of 1.7.10's {@code RenderPlayerEvent.Specials.Pre} keep from being drawn on the player being drawn now: {@code renderHelmet} was the
 * item on the head, {@code renderCape} the cape and {@code renderItem} the held item; a cancelled event left out all of them. The render thread draws one
 * player after the other, from the first layer ({@link #clear}) to the last ({@link #takeRefused}).
 */
public final class HiddenSpecials {
    private static boolean refused, helmet, cape, item;

    private HiddenSpecials() {}

    static void clear() {
        refused = helmet = cape = item = false;
    }

    public static void told(boolean refused, boolean renderHelmet, boolean renderCape, boolean renderItem) {
        HiddenSpecials.refused = refused;
        helmet = refused || !renderHelmet;
        cape = refused || !renderCape;
        item = refused || !renderItem;
    }

    /** At the last layer: whether the event was cancelled. Nothing stays hidden after it. */
    static boolean takeRefused() {
        boolean was = refused;
        clear();
        return was;
    }

    public static boolean hides(RenderLayer<?, ?> layer) {
        return helmet && layer instanceof CustomHeadLayer || cape && layer instanceof CapeLayer || item && layer instanceof ItemInHandLayer
                || refused && layer instanceof Deadmau5EarsLayer;
    }
}
