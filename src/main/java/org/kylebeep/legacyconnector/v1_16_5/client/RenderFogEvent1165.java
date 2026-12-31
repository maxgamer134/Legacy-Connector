package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 36's {@code EntityViewRenderEvent.RenderFogEvent}, posted where Forge 36 posted it: Forge 36's {@code FogRenderer.setupFog} fired it
 * ({@code ForgeHooksClient.onFogRender}) at the end of vanilla's linear fog branch only, after {@code fogStart}, {@code fogEnd} and
 * {@code fogMode(LINEAR)}. Vanilla 1.16.5 set exp2 fog under water and left without it, and a cancelled {@code FogDensity} skipped the whole branch,
 * so it is posted ({@link #post}) from NeoForge's fog event when the camera is not in water and the density event was not cancelled
 * ({@link FogDensity1165}). Its listeners' fog calls go into NeoForge's event ({@link GlState1165}). Not cancelable; its result (Forge 36's
 * {@code @HasResult}) was never read, but listeners set it ({@code setResult}, from {@code LegacyForgeEvent}). Getters carry the Forge 36 and the later names.
 */
/* Forge 36's EntityViewRenderEvent.RenderFogEvent extended EntityViewRenderEvent, a 1.16 jar's NeoForge ViewportEvent: so does this (abstract,
 * native mods cannot listen to it). Forge's result methods are declared here, as LegacyForgeEvent declared them. */
@legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult
public class RenderFogEvent1165 extends net.neoforged.neoforge.client.event.ViewportEvent {
    public void setResult(legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result result) {
        legacyconnector.v1_20_1.ForgeApi1201.eventSetResult(this, result);
    }

    public legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result getResult() {
        return legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(this);
    }

    public boolean hasResult() {
        return legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(this);
    }

    public net.neoforged.bus.api.EventPriority getPhase() {
        return legacyconnector.v1_20_1.ForgeApi1201.eventGetPhase(this);
    }

    private final ViewportEvent.RenderFog fog;
    private final float farPlaneDistance;

    public RenderFogEvent1165(ViewportEvent.RenderFog fog, float farPlaneDistance) {
        super(fog == null ? null : fog.getRenderer(), fog == null ? null : fog.getCamera(), fog == null ? 0 : fog.getPartialTick());
        this.fog = fog;
        this.farPlaneDistance = farPlaneDistance;
    }

    /** Whether Forge 36 posted the event for a fog setup with the camera in {@code type}: not under water (vanilla's exp2 branch). */
    static boolean postedFor(FogType type) {
        return type != FogType.WATER;
    }

    /** Posts the event for {@code event} when Forge 36 would have (see the class comment); the density event was not cancelled. */
    static void post(ViewportEvent.RenderFog event) {
        if (!postedFor(event.getType())) return;
        // Forge 36 passed the fog end vanilla's linear branch had just set
        NeoForge.EVENT_BUS.post(new RenderFogEvent1165(event, event.getFarPlaneDistance()));
    }

    public float getFarPlaneDistance() {
        return farPlaneDistance;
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

    /** Forge 28's {@code getFogMode()}: the number 1.14's {@code FogRenderer.setupFog} was called with, -1 for the sky's fog and 0 for the terrain's. */
    public int getFogMode() {
        return fog.getMode() == FogRenderer.FogMode.FOG_SKY ? -1 : 0;
    }

    public FogRenderer.FogMode getMode() {
        return fog.getMode();
    }
}
