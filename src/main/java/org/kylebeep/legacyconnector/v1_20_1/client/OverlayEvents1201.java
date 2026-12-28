package org.kylebeep.legacyconnector.v1_20_1.client;

import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.LayeredDraw;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;

/**
 * The overlay events of the vignette, the spyglass, what a helmet shows, the frost and the portal. Forge 1.20.1 posted a Pre and a Post for each of them, every
 * frame, drawn or not ({@code ForgeGui.render}: Pre, and unless it is cancelled the overlay and Post). They are one layer in 1.21.1, with one pair of events:
 * a mod asking for the spyglass never got its event, and a mod that cancelled the vignette took the pumpkin away too. Each gets NeoForge's event under Forge's id,
 * in its turn ({@link CameraOverlays}).
 */
public final class OverlayEvents1201 implements CameraOverlays.Events {
    private final IEventBus bus;

    private OverlayEvents1201(IEventBus bus) {
        this.bus = bus;
    }

    public static void register(IEventBus bus) {
        CameraOverlays.add(bus, new OverlayEvents1201(bus));
    }

    private static VanillaGuiOverlay overlay(CameraOverlays.Part part) {
        return switch (part) {
            case VIGNETTE -> VanillaGuiOverlay.VIGNETTE;
            case SPYGLASS -> VanillaGuiOverlay.SPYGLASS;
            case HELMET -> VanillaGuiOverlay.HELMET;
            case FROSTBITE -> VanillaGuiOverlay.FROSTBITE;
            case PORTAL -> VanillaGuiOverlay.PORTAL;
        };
    }

    @Override
    public boolean pre(CameraOverlays.Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer) {
        return bus.post(new RenderGuiLayerEvent.Pre(graphics, delta, overlay(part).id(), layer)).isCanceled();
    }

    @Override
    public void post(CameraOverlays.Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer) {
        bus.post(new RenderGuiLayerEvent.Post(graphics, delta, overlay(part).id(), layer));
    }
}
