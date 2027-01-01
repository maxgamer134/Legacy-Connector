package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.random.RandomGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The bottom of the world up to 1.7.10: dark specks in the air of the lowest eight layers and, where little sky light comes, fog that closes in to five blocks.
 * 1.8 took both out. Only the dimensions of 1.7.10 mods have them here, whose provider says so ({@code getWorldHasVoidParticles}); most that answer say no. Heights
 * count from the level's real bottom.
 */
public final class VoidFog1710 {
    private static final int REACH = 16;
    private static final int LAYERS = 8;
    private static final java.util.Random RANDOM = new java.util.Random();

    private VoidFog1710() {}

    /** The thousand tries of each client tick. */
    static void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        int bottom = mc.level.getMinBuildHeight();
        int y = Mth.floor(mc.player.getEyeY()); // 1.7.10's player stood at its eyes
        if (y - bottom >= LAYERS + REACH || LegacyDimensionEffects.withVoidFog() == null) return;
        int x = Mth.floor(mc.player.getX()), z = Mth.floor(mc.player.getZ());
        var at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 1000; i++) {
            at.set(x + spread(RANDOM), y + spread(RANDOM), z + spread(RANDOM));
            if (!mc.level.getBlockState(at).isAir() || !shows(at.getY() - bottom, RANDOM)) continue;
            // 1.7.10's "depthsuspend" is the speck of "townaura"
            mc.level.addParticle(ParticleTypes.MYCELIUM, at.getX() + RANDOM.nextFloat(), at.getY() + RANDOM.nextFloat(), at.getZ() + RANDOM.nextFloat(), 0.0D, 0.0D, 0.0D);
        }
    }

    private static int spread(RandomGenerator random) {
        return random.nextInt(REACH) - random.nextInt(REACH);
    }

    static boolean shows(int layer, RandomGenerator random) {
        return random.nextInt(LAYERS) > layer;
    }

    /** How far one sees at most with this much sky light (0 to 15), the eyes this high above the bottom; infinite where nothing closes in. */
    static float sight(int skyLight, double eyes) {
        double open = skyLight / 16.0D + (eyes + 4.0D) / 32.0D;
        if (open >= 1.0D) return Float.POSITIVE_INFINITY;
        open = Math.max(open, 0.0D);
        return Math.max(100.0F * (float) (open * open), 5.0F);
    }

    /** Before the fog events, whose handlers may set another: they see the fog of the game with this in it. */
    static void fog(ViewportEvent.RenderFog e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || e.getType() != FogType.NONE || !(e.getCamera().getEntity() instanceof LivingEntity seer)) return;
        if (seer.hasEffect(MobEffects.BLINDNESS) || seer.hasEffect(MobEffects.DARKNESS) || seer instanceof net.minecraft.world.entity.player.Player p && p.isCreative()) return;
        double eyes = seer.getEyePosition((float) e.getPartialTick()).y - mc.level.getMinBuildHeight();
        if (eyes >= 28.0D || LegacyDimensionEffects.withVoidFog() == null) return;
        var body = BlockPos.containing(seer.getX(), seer.getY() + seer.getBbHeight() * 0.66D, seer.getZ());
        float far = sight(mc.level.getBrightness(LightLayer.SKY, body), eyes);
        if (far >= mc.gameRenderer.getRenderDistance()) return;
        boolean sky = e.getMode() == FogRenderer.FogMode.FOG_SKY;
        float[] planes = planes(sky, mc.level.effects().isFoggyAt((int) seer.getX(), (int) seer.getZ()), far);
        e.setNearPlaneDistance(planes[0]);
        e.setFarPlaneDistance(planes[1]);
        e.setCanceled(true);
    }

    /** Where the fog starts and ends for this sight. The dense fog of a provider ({@code doesXZShowFog}) is set last and so counts for the sky too. */
    static float[] planes(boolean sky, boolean dense, float far) {
        if (dense) return new float[] {far * 0.05F, Math.min(far, 192.0F) * 0.5F};
        return new float[] {sky ? 0.0F : far * 0.75F, far};
    }
}
