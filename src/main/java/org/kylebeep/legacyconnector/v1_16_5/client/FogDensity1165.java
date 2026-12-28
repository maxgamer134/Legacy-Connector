package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 36 to 40's {@code EntityViewRenderEvent.FogDensity} (NeoForge has no density event): posted on the game bus before NeoForge's
 * {@code ViewportEvent.RenderFog} reaches other listeners. Cancelled, it does what Forge 36's {@code setupFog} did: it sets the fog density and keeps the
 * fog equation and range GL held before this setup or a listener set ({@link GlState1165#densityFromEvent}); the density shows where that equation is
 * exponential (drawn as {@link GlState1165} describes), and no {@link RenderFogEvent1165} follows. Not cancelled, Forge 36's {@code RenderFogEvent}
 * follows where Forge 36 posted it ({@link RenderFogEvent1165#post}). The fog is measured around the camera (1.16's eye-radial distance).
 * Getters carry the Forge 36 and the later names.
 */
/* Forge 36's EntityViewRenderEvent.FogDensity extended EntityViewRenderEvent, which a 1.16 jar reads as NeoForge's ViewportEvent: so does this
 * (a mod's code handing it to a method taking the base event verifies). ViewportEvent is abstract: native mods cannot listen to it. */
public class FogDensity1165 extends net.neoforged.neoforge.client.event.ViewportEvent implements ICancellableEvent {
    private static boolean installed;

    private final ViewportEvent.RenderFog fog;
    private float density;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ViewportEvent.RenderFog.class, FogDensity1165::fromRenderFog);
    }

    public FogDensity1165(ViewportEvent.RenderFog fog, float density) {
        super(fog == null ? null : fog.getRenderer(), fog == null ? null : fog.getCamera(), fog == null ? 0 : fog.getPartialTick());
        this.fog = fog;
        this.density = density;
    }

    private static void fromRenderFog(ViewportEvent.RenderFog event) {
        FogDensity1165 legacy = new FogDensity1165(event, 0.1F);
        NeoForge.EVENT_BUS.post(legacy);
        if (!legacy.isCanceled()) {
            // Forge 36: vanilla's branches ran, and the linear one ended with RenderFogEvent
            RenderFogEvent1165.post(event);
            return;
        }
        // GlState1165 (installed with this event) puts the range into the event at its end
        GlState1165.densityFromEvent(legacy.getDensity());
        event.setFogShape(FogShape.SPHERE);
    }

    public float getDensity() {
        return density;
    }

    public void setDensity(float density) {
        this.density = density;
    }

    public GameRenderer getRenderer() {
        return Minecraft.getInstance().gameRenderer;
    }

    public Camera getInfo() {
        return fog.getCamera();
    }

    public Camera getCamera() {
        return fog.getCamera();
    }

    public double getRenderPartialTicks() {
        return fog.getPartialTick();
    }

    public double getPartialTicks() {
        return fog.getPartialTick();
    }

    public double getPartialTick() {
        return fog.getPartialTick();
    }

    public FogRenderer.FogMode getType() {
        return fog.getMode();
    }

    public FogRenderer.FogMode getMode() {
        return fog.getMode();
    }

    public boolean isCancelable() {
        return true;
    }
}
