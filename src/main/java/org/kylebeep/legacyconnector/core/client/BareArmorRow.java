package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Forge 36 to 47 moved {@code leftHeight} up by the armour row after drawing its armour overlay, armour worn or not; 1.21.1 moves it only for worn armour, and a
 * legacy mod's bar sat 10 points low. The 10 points are added to what legacy code reads (the instances handed to overlays, the 1.16.5 statics) and taken off
 * again on the way back to the game's GUI, so native mods and the game's own layers keep 1.21.1's places.
 */
public final class BareArmorRow {
    private static final int ROW = 10;
    private static boolean bare;

    private BareArmorRow() {}

    /** What the game's {@code leftHeight} lacks of Forge's at this point of the frame. */
    public static int missing() {
        return bare ? ROW : 0;
    }

    static void newFrame() {
        bare = false;
    }

    /** {@code survival}: Forge's {@code shouldDrawSurvivalElements}, without which it drew no armour overlay. */
    static void drawn(ResourceLocation layer, boolean survival, int armour) {
        if (survival && armour <= 0 && VanillaGuiLayers.ARMOR_LEVEL.equals(layer)) bare = true;
    }

    /** Both listeners run before the legacy handlers of the same events, which read the height. */
    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> newFrame());
        bus.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gameMode != null && mc.getCameraEntity() instanceof Player player) drawn(e.getName(), mc.gameMode.canHurtPlayer(), player.getArmorValue());
        });
    }
}
