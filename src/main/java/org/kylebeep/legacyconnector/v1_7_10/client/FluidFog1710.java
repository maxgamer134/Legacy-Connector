package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import net.minecraft.client.Camera;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.kylebeep.legacyconnector.client.OldFogColor;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * The fog inside a mod's own fluid. 1.7.10's EntityRenderer went by the material of the block at the eyes, and a fluid block of the water or lava material (oil,
 * fuel) got their fog and colour. The game asks its fluid states, which hosted fluid blocks do not have. Its own water and lava keep its own fog.
 */
final class FluidFog1710 {
    private FluidFog1710() {}

    /** The water or lava material the viewer's eyes are in, if it is a mod's fluid; else null. */
    static Material at(Camera camera) {
        var entity = camera.getEntity();
        if (entity == null) return null;
        var level = entity.level();
        var at = camera.getBlockPosition();
        var state = level.getBlockState(at);
        if (state.isAir()) return null;
        Block block = BlockBridge.legacyBlock(state);
        if (block == null || block.mcc$vanilla != null) return null;
        // ActiveRenderInfo.getBlockAtEntityViewpoint: at or above a liquid's surface, the block over it
        if (block.getMaterial().isLiquid() && camera.getPosition().y >= surface(at.getY(), BlockBridge.legacyMeta(state))) {
            block = BlockBridge.legacyBlock(level.getBlockState(at.above()));
        }
        return material(block);
    }

    static float surface(int y, int meta) {
        return y + 1 - (BlockLiquid.getLiquidHeightPercent(meta) - 0.11111111F);
    }

    static Material material(Block block) {
        if (block == null || block.mcc$vanilla != null) return null;
        Material m = block.getMaterial();
        return m == Material.water || m == Material.lava ? m : null;
    }

    /** setupFog's exponential density. */
    static float density(Material material, boolean waterBreathing, int respiration) {
        if (material == Material.lava) return 2.0F;
        return waterBreathing ? 0.05F : 0.1F - respiration * 0.03F;
    }

    /** updateFogColor's colour, before the light. */
    static float[] color(Material material, int respiration) {
        if (material == Material.lava) return new float[] {0.6F, 0.1F, 0.0F};
        float more = respiration * 0.2F;
        return new float[] {0.02F + more, 0.02F + more, 0.2F + more};
    }

    /** True when the viewer is in such a fluid; blindness came first in 1.7.10 and has the game's fog. */
    static boolean fog(ViewportEvent.RenderFog e, EntityLivingBase viewer) {
        if (e.getType() != net.minecraft.world.level.material.FogType.NONE || !(e.getCamera().getEntity() instanceof LivingEntity living)
                || living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)) return false;
        Material material = at(e.getCamera());
        if (material == null) return false;
        float density = density(material, living.hasEffect(MobEffects.WATER_BREATHING), EnchantmentHelper.getRespiration(viewer));
        LegacyFog.inFluid(density);
        LegacyFog.setExp(e, density);
        e.setCanceled(true);
        return true;
    }

    static void color(ViewportEvent.ComputeFogColor e, EntityLivingBase viewer) {
        if (e.getCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) return;
        float partial = (float) e.getPartialTick();
        Material material = at(e.getCamera());
        if (material == null) return;
        float[] c = OldFogColor.of(color(material, EnchantmentHelper.getRespiration(viewer)), e.getCamera(), partial, 16, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(viewer)).getVoidFogYFactor(), true);
        e.setRed(c[0]);
        e.setGreen(c[1]);
        e.setBlue(c[2]);
    }
}
