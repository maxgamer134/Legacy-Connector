package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;

/**
 * What the handlers of 1.7.10's {@code RenderPlayerEvent.Specials.Pre} keep from being drawn on a player: {@code renderHelmet} was the item on the head,
 * {@code renderCape} the cape and {@code renderItem} the held item; a cancelled event left out all of them, the ears and the arrows that stick in the
 * player. It holds from the player's first layer ({@link #clear}) to the last ({@link #takeRefused}), and for that player only: what draws a held item can
 * draw another player in between.
 */
public final class HiddenSpecials {
    private record Told(boolean refused, boolean helmet, boolean cape, boolean item) {}

    private static final Map<Entity, Told> TOLD = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private HiddenSpecials() {}

    static void clear(Entity player) {
        TOLD.remove(player);
    }

    public static void told(Entity player, boolean refused, boolean renderHelmet, boolean renderCape, boolean renderItem) {
        TOLD.put(player, new Told(refused, refused || !renderHelmet, refused || !renderCape, refused || !renderItem));
    }

    /** At the last layer: whether the event was cancelled. Nothing stays hidden after it. */
    static boolean takeRefused(Entity player) {
        Told told = TOLD.remove(player);
        return told != null && told.refused;
    }

    public static boolean hides(RenderLayer<?, ?> layer, Entity player) {
        Told told = TOLD.isEmpty() ? null : TOLD.get(player);
        return told != null && (told.helmet && layer instanceof CustomHeadLayer || told.cape && layer instanceof CapeLayer
                || told.item && layer instanceof ItemInHandLayer || told.refused && (layer instanceof Deadmau5EarsLayer || layer instanceof ArrowLayer));
    }
}
