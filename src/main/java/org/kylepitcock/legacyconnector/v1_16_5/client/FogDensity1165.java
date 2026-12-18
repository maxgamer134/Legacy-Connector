package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 36 to 40's {@code EntityViewRenderEvent.FogDensity} (NeoForge has no density event): posted on the game bus before NeoForge's
 * {@code ViewportEvent.RenderFog} reaches other listeners. Cancelled with a density, it sets the fog as 1.16's exponential fog of that density looked:
 * linear from the camera to {@code 2 / density} (where 1.16's {@code exp2} fog was about 98% thick); a density of 0 or less means no fog.
 * Getters carry the Forge 36 and the later names.
 */
public class FogDensity1165 extends Event implements ICancellableEvent {
    private static boolean installed;

    private final ViewportEvent.RenderFog fog;
    private float density;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ViewportEvent.RenderFog.class, FogDensity1165::fromRenderFog);
    }

    public FogDensity1165(ViewportEvent.RenderFog fog, float density) {
        this.fog = fog;
        this.density = density;
    }

    private static void fromRenderFog(ViewportEvent.RenderFog event) {
        FogDensity1165 legacy = new FogDensity1165(event, 0.1F);
        NeoForge.EVENT_BUS.post(legacy);
        if (!legacy.isCanceled()) return;
        float d = legacy.getDensity();
        if (d <= 0.0F) {
            event.setNearPlaneDistance(1.0E6F);
            event.setFarPlaneDistance(1.0E6F + 1.0F);
        } else {
            event.setNearPlaneDistance(0.0F);
            event.setFarPlaneDistance(2.0F / d);
        }
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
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
