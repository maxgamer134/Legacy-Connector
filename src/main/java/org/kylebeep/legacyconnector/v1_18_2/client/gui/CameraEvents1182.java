package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.RenderGameOverlay1182.ElementType;

/**
 * The HUD events of Forge 36 to 40 for the five parts of 1.21.1's camera layer. Forge 40 posted a layer event around each of its five elements in every frame,
 * and none for one a mod disabled; Forge 36 posted {@code VIGNETTE} with fancy graphics, {@code HELMET} always (37 no longer) and {@code PORTAL} unless the player is
 * nauseous ({@code ForgeIngameGui}).
 */
final class CameraEvents1182 implements CameraOverlays.Events {
    private final IEventBus bus;

    CameraEvents1182(IEventBus bus) {
        this.bus = bus;
    }

    static IIngameOverlay1182 element(CameraOverlays.Part part) {
        return switch (part) {
            case VIGNETTE -> ForgeIngameGui1182.VIGNETTE_ELEMENT;
            case SPYGLASS -> ForgeIngameGui1182.SPYGLASS_ELEMENT;
            case HELMET -> ForgeIngameGui1182.HELMET_ELEMENT;
            case FROSTBITE -> ForgeIngameGui1182.FROSTBITE_ELEMENT;
            case PORTAL -> ForgeIngameGui1182.PORTAL_ELEMENT;
        };
    }

    /** Forge 36's element type of the part, or null when it posted none for it now. */
    static ElementType type(CameraOverlays.Part part, boolean fancy, boolean nausea) {
        return switch (part) {
            case VIGNETTE -> fancy ? ElementType.VIGNETTE : null;
            case HELMET -> ElementType.HELMET;
            case PORTAL -> nausea ? null : ElementType.PORTAL;
            case SPYGLASS, FROSTBITE -> null;
        };
    }

    private static ElementType type(CameraOverlays.Part part) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return type(part, true, false);
        return type(part, Minecraft.useFancyGraphics(), mc.player != null && mc.player.hasEffect(MobEffects.CONFUSION));
    }

    private <T extends Event> T send(T event) {
        return bus.post(event);
    }

    @Override
    public boolean pre(CameraOverlays.Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer) {
        IIngameOverlay1182 element = element(part);
        if (OverlayRegistry1182.disabled(element)) return true;
        var window = Minecraft.getInstance().getWindow();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        if (send(new RenderGameOverlay1182.PreLayer(graphics.pose(), partial, window, element)).isCanceled()) return true;
        ElementType type = type(part);
        return type != null && send(new RenderGameOverlay1182.Pre(graphics.pose(), partial, window, type)).isCanceled();
    }

    @Override
    public void post(CameraOverlays.Part part, GuiGraphicsExtractor graphics, DeltaTracker delta, LayeredDraw.Layer layer) {
        var window = Minecraft.getInstance().getWindow();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        ElementType type = type(part);
        if (type != null) send(new RenderGameOverlay1182.Post(graphics.pose(), partial, window, type));
        send(new RenderGameOverlay1182.PostLayer(graphics.pose(), partial, window, element(part)));
    }
}
