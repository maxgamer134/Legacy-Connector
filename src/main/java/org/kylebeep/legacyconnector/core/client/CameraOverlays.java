package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.LayeredDraw;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The vignette, the spyglass, what a helmet shows, the frost and the portal: one layer in 1.21.1 with one pair of events, overlays (1.16: elements) of their own
 * in Forge up to 1.20.1, each with a Pre before it was drawn and a Post after it, in turn ({@code ForgeIngameGui.render}, {@code ForgeGui.render}): what a mod draws
 * in the Pre of the portal lies over the pumpkin and under the portal. The layer's Pre starts the walk, {@code GuiCameraOverlaysMixin} moves it on where the game
 * goes from one part to the next and leaves out what a mod cancelled, and the layer's Post ends it. Where another mod draws the layer its own way, nothing moves the
 * walk on, and all of it but the first Pre follows after the layer.
 */
public final class CameraOverlays {
    /** In the order both games draw them. */
    public enum Part { VIGNETTE, SPYGLASS, HELMET, FROSTBITE, PORTAL }

    /** One old Forge's events. */
    public interface Events {
        /** Posts the event before the part is drawn; true when a mod cancelled it: it is not drawn then and has no Post, as in Forge. */
        boolean pre(Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer);

        void post(Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer);
    }

    private static final Part[] PARTS = Part.values();
    /** The walk of the game's own bus; the render thread's. */
    private static CameraOverlays current;

    private final IEventBus bus;
    private final List<Events> events = new ArrayList<>();
    private final Set<Part> cancelled = EnumSet.noneOf(Part.class);
    /** The part being drawn, or -1 outside the layer and with a hidden HUD. */
    private int at = -1;
    private GuiGraphicsExtractor graphics;
    private DeltaTracker delta;
    private LayeredDraw.Layer layer;

    private CameraOverlays(IEventBus bus) {
        this.bus = bus;
        bus.addListener(EventPriority.LOWEST, (RenderGuiLayerEvent.Pre e) -> {
            if (e.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) begin(e.getGuiGraphics(), e.getPartialTick(), e.getLayer());
        });
        bus.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Post e) -> {
            if (e.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) end();
        });
    }

    /** Adds one Forge's events to the walk on this bus. */
    public static synchronized void add(IEventBus bus, Events events) {
        if (current == null || current.bus != bus) current = new CameraOverlays(bus);
        current.events.add(events);
    }

    /** The game is about to draw this part: the ones before it are done. */
    public static void reach(Part part) {
        if (current != null) current.walk(part.ordinal());
    }

    /** Whether a mod cancelled this part in the frame being drawn. */
    public static boolean cancelled(Part part) {
        return current != null && current.cancelled.contains(part);
    }

    private void begin(GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer) {
        // a frame that failed half way is not finished later
        cancelled.clear();
        at = -1;
        if (!HudShown.now()) return;
        this.graphics = graphics;
        this.delta = delta;
        this.layer = layer;
        at = 0;
        pre();
    }

    private void walk(int to) {
        if (at < 0) return;
        while (at < to) {
            post();
            at++;
            pre();
        }
    }

    private void end() {
        if (at >= 0) {
            walk(PARTS.length - 1);
            post();
        }
        at = -1;
        cancelled.clear();
        graphics = null;
        delta = null;
        layer = null;
    }

    private void pre() {
        Part part = PARTS[at];
        for (Events e : events) if (e.pre(part, graphics, delta, layer)) cancelled.add(part);
    }

    private void post() {
        Part part = PARTS[at];
        if (!cancelled.contains(part)) for (Events e : events) e.post(part, graphics, delta, layer);
    }
}
