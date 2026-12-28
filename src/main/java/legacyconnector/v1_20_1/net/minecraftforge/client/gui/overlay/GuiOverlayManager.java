package legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay;

import java.util.List;

/**
 * Forge 1.20.1's overlay list. The layer registers overlays straight with NeoForge's layer stack; the overlays legacy mods registered are kept here so a
 * lookup answers the same {@link NamedGuiOverlay} the render events carry.
 */
public final class GuiOverlayManager {
    private GuiOverlayManager() {
    }

    /** The overlays legacy mods registered ({@code RegisterGuiOverlaysEvent}), by id, in registration order. */
    private static final java.util.Map<net.minecraft.resources.Identifier, NamedGuiOverlay> REGISTERED = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    /** Called by {@code RegisterGuiOverlaysEvent} for each overlay it registers. */
    public static NamedGuiOverlay mcc$registered(net.minecraft.resources.Identifier id, IGuiOverlay overlay) {
        NamedGuiOverlay named = new NamedGuiOverlay(id, overlay);
        REGISTERED.put(id, named);
        return named;
    }

    /** The vanilla overlays, then the ones legacy mods registered. */
    public static List<NamedGuiOverlay> getOverlays() {
        List<NamedGuiOverlay> out = new java.util.ArrayList<>();
        for (VanillaGuiOverlay v : VanillaGuiOverlay.values()) out.add(v.type());
        synchronized (REGISTERED) {
            out.addAll(REGISTERED.values());
        }
        return out;
    }

    /**
     * Forge 1.20.1's lookup by id: a vanilla overlay by its Forge id ({@code minecraft:player_health}) or its 1.21.1 layer id, or an
     * overlay a legacy mod registered; null for an unknown id, as Forge answered. The answer is the object {@code RenderGuiOverlayEvent.getOverlay()}
     * carries for that overlay, so a mod comparing the two finds it.
     */
    public static NamedGuiOverlay findOverlay(net.minecraft.resources.Identifier id) {
        if (id == null) return null;
        VanillaGuiOverlay vanilla = VanillaGuiOverlay.mcc$byId(id);
        if (vanilla == null) vanilla = VanillaGuiOverlay.byLayer(id);
        return vanilla != null ? vanilla.type() : REGISTERED.get(id);
    }

    /** The overlay a legacy mod registered under {@code id}, or null. */
    public static NamedGuiOverlay mcc$registered(net.minecraft.resources.Identifier id) {
        return REGISTERED.get(id);
    }
}
