package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Forge 1.18.2's {@code OverlayRegistry} (Forge 43: {@code RegisterGuiOverlaysEvent}). Forge 40 mods register overlays during client setup, after
 * NeoForge's {@code RegisterGuiLayersEvent}; so the layer registers slot layers then (below all, above all, and below and above every vanilla layer
 * an element stands for), and each slot draws the overlays mods put there, in registration order, with Forge 40's layer events around each one.
 * Disabling a vanilla element hides its NeoForge layer ({@link GuiEvents1182}).
 */
public final class OverlayRegistry1182 {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String TOP = "top";
    private static final String BOTTOM = "bottom";
    private static final Map<IIngameOverlay1182, OverlayEntry> ENTRIES = new LinkedHashMap<>();
    private static final Map<String, List<OverlayEntry>> SLOTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<IIngameOverlay1182> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public OverlayRegistry1182() {}

    public static class OverlayEntry {
        private final IIngameOverlay1182 overlay;
        private final String displayName;
        private boolean enabled = true;

        public OverlayEntry(IIngameOverlay1182 overlay, String displayName) {
            this.overlay = overlay;
            this.displayName = displayName;
        }

        public IIngameOverlay1182 getOverlay() {
            return overlay;
        }

        public String getDisplayName() {
            return displayName;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static synchronized IIngameOverlay1182 registerOverlayBottom(String displayName, IIngameOverlay1182 overlay) {
        return add(BOTTOM, -1, displayName, overlay);
    }

    public static synchronized IIngameOverlay1182 registerOverlayBelow(IIngameOverlay1182 other, String displayName, IIngameOverlay1182 overlay) {
        return relative(other, displayName, overlay, false);
    }

    public static synchronized IIngameOverlay1182 registerOverlayAbove(IIngameOverlay1182 other, String displayName, IIngameOverlay1182 overlay) {
        return relative(other, displayName, overlay, true);
    }

    public static synchronized IIngameOverlay1182 registerOverlayTop(String displayName, IIngameOverlay1182 overlay) {
        return add(TOP, -1, displayName, overlay);
    }

    public static synchronized void enableOverlay(IIngameOverlay1182 overlay, boolean enable) {
        OverlayEntry entry = entry(overlay, null);
        entry.enabled = enable;
    }

    public static synchronized OverlayEntry getEntry(IIngameOverlay1182 overlay) {
        return ENTRIES.get(overlay);
    }

    public static synchronized List<OverlayEntry> orderedEntries() {
        return new ArrayList<>(ENTRIES.values());
    }

    /** True when a mod disabled the vanilla element standing for this NeoForge layer. */
    static synchronized boolean disabled(Identifier layer) {
        IIngameOverlay1182 element = ForgeIngameGui1182.elementOf(layer);
        return element != null && disabled(element);
    }

    /** True when a mod disabled this element. */
    static synchronized boolean disabled(IIngameOverlay1182 element) {
        OverlayEntry entry = ENTRIES.get(element);
        return entry != null && !entry.enabled;
    }

    private static OverlayEntry entry(IIngameOverlay1182 overlay, String name) {
        return ENTRIES.computeIfAbsent(overlay, o -> new OverlayEntry(o, name != null ? name : String.valueOf(ForgeIngameGui1182.layerOf(o))));
    }

    private static IIngameOverlay1182 relative(IIngameOverlay1182 other, String displayName, IIngameOverlay1182 overlay, boolean above) {
        Identifier layer = ForgeIngameGui1182.layerOf(other);
        if (layer != null) return add((above ? "above:" : "below:") + layer, above ? -1 : 0, displayName, overlay);
        // next to another mod's overlay: in its slot, right before or after it
        for (Map.Entry<String, List<OverlayEntry>> slot : SLOTS.entrySet()) {
            List<OverlayEntry> list = slot.getValue();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).overlay == other) return add(slot.getKey(), above ? i + 1 : i, displayName, overlay);
            }
        }
        return add(TOP, -1, displayName, overlay);
    }

    private static IIngameOverlay1182 add(String slot, int index, String displayName, IIngameOverlay1182 overlay) {
        OverlayEntry entry = entry(overlay, displayName);
        List<OverlayEntry> list = SLOTS.computeIfAbsent(slot, k -> new java.util.concurrent.CopyOnWriteArrayList<>());
        list.remove(entry);
        if (index < 0 || index > list.size()) list.add(entry);
        else list.add(index, entry);
        return overlay;
    }

    /** Registers the slot layers (the layer's {@code RegisterGuiLayersEvent} listener). */
    public static void registerLayers(RegisterGuiLayersEvent e) {
        e.registerBelowAll(id(BOTTOM), (g, d) -> render(BOTTOM, g, d));
        for (Identifier layer : ForgeIngameGui1182.vanillaLayers()) {
            String below = "below:" + layer;
            String above = "above:" + layer;
            e.registerBelow(layer, id("below_" + layer.getPath()), (g, d) -> render(below, g, d));
            e.registerAbove(layer, id("above_" + layer.getPath()), (g, d) -> render(above, g, d));
        }
        e.registerAboveAll(id(TOP), (g, d) -> render(TOP, g, d));
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("legacyconnector", "overlays1182_" + name);
    }

    private static void render(String slot, GuiGraphicsExtractor graphics, DeltaTracker delta) {
        List<OverlayEntry> list = SLOTS.get(slot);
        if (list == null || list.isEmpty() || !org.kylebeep.legacyconnector.core.client.HudShown.now()) return;
        Minecraft mc = Minecraft.getInstance();
        ForgeIngameGui1182 gui = ForgeIngameGui1182.instance();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        try {
            for (OverlayEntry entry : list) {
                if (!entry.enabled || FAILED.contains(entry.overlay)) continue;
                if (NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.PreLayer(graphics.pose(), partial, mc.getWindow(), entry.overlay)).isCanceled()) continue;
                try {
                    entry.overlay.render(gui, graphics.pose(), partial, width, height);
                } catch (RuntimeException | LinkageError ex) {
                    FAILED.add(entry.overlay);
                    LOG.warn("1.18.2 HUD overlay '{}' failed and is skipped from now on", entry.displayName, ex);
                }
                NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.PostLayer(graphics.pose(), partial, mc.getWindow(), entry.overlay));
            }
        } finally {
            ForgeIngameGui1182.writeBack(gui);
        }
    }
}
