package org.kylebeep.legacyconnector.client;

import net.minecraft.core.BlockPos;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * What {@code EntityRenderer.updateFogColor} of 1.7.10 and 1.12.2 still did to the colour a fluid gave the fog before mods could change it: darker by the light at
 * the player (followed slowly, {@code fogColor1}), towards the void and under a boss, brighter with night vision.
 */
public final class OldFogColor {
    private OldFogColor() {}

    /** The light followed at the viewer's feet, and at its eyes: 1.7.10's own player stood at its eyes ({@code posY}). */
    private static final float[] light = new float[2], lightBefore = new float[2];

    public static void register(IEventBus bus) {
        bus.addListener((ClientTickEvent.Post e) -> {
            if (!LegacyMods.hasFamily("1.7.10") && !LegacyMods.hasFamily("1.12.2")) return;
            var mc = Minecraft.getInstance();
            var viewer = mc.getCameraEntity();
            if (mc.level == null || viewer == null || mc.isPaused()) return;
            tick(brightness(mc.level, viewer.blockPosition()), brightness(mc.level, BlockPos.containing(viewer.getEyePosition())));
        });
    }

    private static float brightness(Level level, BlockPos at) {
        return LightTexture.getBrightness(level.dimensionType(), level.getMaxLocalRawBrightness(at));
    }

    static void tick(float... brightness) {
        for (int i = 0; i < light.length; i++) {
            lightBefore[i] = light[i];
            light[i] += (brightness[i] - light[i]) * 0.1F;
        }
    }

    /** The fog's brightness: the followed light, washed out by the share {@code far} the view distance takes (chunks / 16 in 1.7.10, / 32 in 1.12.2, their farthest). */
    static float brightness(int place, float partial, float far) {
        far = Math.min(far, 1.0F);
        return (lightBefore[place] + (light[place] - lightBefore[place]) * partial) * (1.0F - far) + far;
    }

    /** {@code EntityRenderer.fogColor1} ({@code partial} 1) and {@code fogColor2} (0) of 1.7.10. */
    public static float followed(float partial) {
        return brightness(place(), partial, far());
    }

    /** A mod writes {@code fogColor1} ({@code now}) or {@code fogColor2}: the light is followed on from there. */
    public static void follow(boolean now, float value) {
        follow(place(), now, value, far());
    }

    static void follow(int place, boolean now, float value, float far) {
        if (far < 1.0F) (now ? light : lightBefore)[place] = (value - far) / (1.0F - far); // at the farthest view distance both are always 1
    }

    private static int place() {
        var mc = Minecraft.getInstance();
        return place(true, mc.getCameraEntity() == mc.player);
    }

    private static float far() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() / 16.0F;
    }

    /** {@code farChunks}: the view distance at which the light no longer counts. {@code atEyes}: 1.7.10, whose own player stood at its eyes, which the depth counts from. */
    public static float[] of(float[] color, Camera camera, float partial, int farChunks, double voidFactor, boolean atEyes) {
        var mc = Minecraft.getInstance();
        var viewer = camera.getEntity();
        // both games measured from the bottom of the world, then 0
        boolean eyes = atEyes && viewer == mc.player;
        double depth = (viewer.yOld + (viewer.getY() - viewer.yOld) * partial + (eyes ? viewer.getEyeHeight() : 0) - viewer.level().getMinBuildHeight()) * voidFactor;
        float night = 0.0F;
        if (viewer instanceof LivingEntity living) {
            var blind = living.getEffect(MobEffects.BLINDNESS);
            if (blind != null) depth *= !blind.isInfiniteDuration() && blind.getDuration() < 20 ? 1.0F - blind.getDuration() / 20.0F : 0.0F;
            if (living.hasEffect(MobEffects.NIGHT_VISION)) night = GameRenderer.getNightVisionScale(living, partial);
        }
        return shade(color, brightness(place(atEyes, viewer == mc.player), partial, mc.options.getEffectiveRenderDistance() / (float) farChunks), depth, mc.gameRenderer.getDarkenWorldAmount(partial), night);
    }

    /** Where the light was read: 1.7.10 at {@code posY}, its own player's eyes and another viewer's feet; 1.12.2 at {@code getPositionEyes}. */
    static int place(boolean old, boolean own) {
        return old && !own ? 0 : 1;
    }

    static float[] shade(float[] color, float brightness, double depth, float boss, float night) {
        float r = color[0] * brightness, g = color[1] * brightness, b = color[2] * brightness;
        if (depth < 1.0D) {
            double d = Math.max(depth, 0.0D);
            d *= d;
            r = (float) (r * d);
            g = (float) (g * d);
            b = (float) (b * d);
        }
        if (boss > 0.0F) {
            r = r * (1.0F - boss) + r * 0.7F * boss;
            g = g * (1.0F - boss) + g * 0.6F * boss;
            b = b * (1.0F - boss) + b * 0.6F * boss;
        }
        float most = Math.max(r, Math.max(g, b));
        if (night > 0.0F && most > 0.0F) {
            float full = 1.0F / most;
            r = r * (1.0F - night) + r * full * night;
            g = g * (1.0F - night) + g * full * night;
            b = b * (1.0F - night) + b * full * night;
        }
        return new float[] {r, g, b};
    }
}
