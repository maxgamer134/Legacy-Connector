package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.particle.*;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10's particle names as the particle objects its world renderer made of them ({@code RenderGlobal.doSpawnParticle}). */
public final class Particles1710 {
    private Particles1710() {}

    /** The particles seen from any distance and with every particle setting, or null for another name. */
    public static EntityFX far(String name, World world, EffectRenderer effects, double x, double y, double z, double vx, double vy, double vz) {
        return switch (name) {
            case "hugeexplosion" -> new EntityHugeExplodeFX(world, x, y, z, vx, vy, vz);
            case "largeexplode" -> new EntityLargeExplodeFX(TextureManager.INSTANCE, world, x, y, z, vx, vy, vz);
            case "fireworksSpark" -> new EntityFireworkSparkFX(world, x, y, z, vx, vy, vz, effects);
            default -> null;
        };
    }

    /** The other names, or null for an unknown one. */
    public static EntityFX near(String name, World world, double x, double y, double z, double vx, double vy, double vz) {
        switch (name) {
            case "bubble": return new EntityBubbleFX(world, x, y, z, vx, vy, vz);
            case "suspended": return new EntitySuspendFX(world, x, y, z, vx, vy, vz);
            case "depthsuspend":
            case "townaura": return new EntityAuraFX(world, x, y, z, vx, vy, vz);
            case "happyVillager": return coloured(new EntityAuraFX(world, x, y, z, vx, vy, vz), 82);
            case "crit": return new EntityCritFX(world, x, y, z, vx, vy, vz);
            case "magicCrit": {
                EntityFX fx = new EntityCritFX(world, x, y, z, vx, vy, vz);
                fx.setRBGColorF(fx.getRedColorF() * 0.3F, fx.getGreenColorF() * 0.8F, fx.getBlueColorF());
                fx.nextTextureIndexX();
                return fx;
            }
            case "smoke": return new EntitySmokeFX(world, x, y, z, vx, vy, vz);
            case "largesmoke": return new EntitySmokeFX(world, x, y, z, vx, vy, vz, 2.5F);
            case "mobSpell":
            case "mobSpellAmbient": {
                // the velocity is the colour
                EntityFX fx = new EntitySpellParticleFX(world, x, y, z, 0.0D, 0.0D, 0.0D);
                fx.setRBGColorF((float) vx, (float) vy, (float) vz);
                if (name.equals("mobSpellAmbient")) fx.setAlphaF(0.15F);
                return fx;
            }
            case "spell": return new EntitySpellParticleFX(world, x, y, z, vx, vy, vz);
            case "instantSpell":
            case "witchMagic": {
                EntitySpellParticleFX fx = new EntitySpellParticleFX(world, x, y, z, vx, vy, vz);
                fx.setBaseSpellTextureIndex(144);
                if (name.equals("witchMagic")) {
                    float shade = (float) Math.random() * 0.5F + 0.35F;
                    fx.setRBGColorF(shade, 0.0F, shade);
                }
                return fx;
            }
            case "note": return new EntityNoteFX(world, x, y, z, vx, vy, vz);
            case "portal": return new EntityPortalFX(world, x, y, z, vx, vy, vz);
            case "enchantmenttable": return new EntityEnchantmentTableParticleFX(world, x, y, z, vx, vy, vz);
            case "explode": return new EntityExplodeFX(world, x, y, z, vx, vy, vz);
            case "flame": return new EntityFlameFX(world, x, y, z, vx, vy, vz);
            case "lava": return new EntityLavaFX(world, x, y, z);
            case "footstep": return new EntityFootStepFX(TextureManager.INSTANCE, world, x, y, z);
            case "splash": return new EntitySplashFX(world, x, y, z, vx, vy, vz);
            case "cloud": return new EntityCloudFX(world, x, y, z, vx, vy, vz);
            case "reddust": return new EntityReddustFX(world, x, y, z, (float) vx, (float) vy, (float) vz);
            case "snowballpoof": return new EntityBreakingFX(world, x, y, z, Items.snowball);
            case "slime": return new EntityBreakingFX(world, x, y, z, Items.slime_ball);
            case "dripWater": return new EntityDropParticleFX(world, x, y, z, Material.water);
            case "dripLava": return new EntityDropParticleFX(world, x, y, z, Material.lava);
            case "snowshovel": return new EntitySnowShovelFX(world, x, y, z, vx, vy, vz);
            case "heart": return new EntityHeartFX(world, x, y, z, vx, vy, vz);
            case "angryVillager": return coloured(new EntityHeartFX(world, x, y + 0.5D, z, vx, vy, vz), 81);
            case "wake": return new legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFishWakeFX(world, x, y, z, vx, vy, vz);
            default: return cracking(name, world, x, y, z, vx, vy, vz);
        }
    }

    private static EntityFX coloured(EntityFX fx, int cell) {
        fx.setParticleTextureIndex(cell);
        fx.setRBGColorF(1.0F, 1.0F, 1.0F);
        return fx;
    }

    /** {@code iconcrack_<item>[_<damage>]}, {@code blockcrack_<block>_<meta>} and {@code blockdust_<block>_<meta>}, by numeric id. */
    private static EntityFX cracking(String name, World world, double x, double y, double z, double vx, double vy, double vz) {
        int[] ids = ids(name);
        if (ids == null) return null;
        if (name.startsWith("iconcrack_")) {
            Item item = Item.getItemById(ids[0]);
            return item == null ? null : new EntityBreakingFX(world, x, y, z, vx, vy, vz, item, ids[1]);
        }
        Block block = Block.getBlockById(ids[0]);
        if (block == null) return null;
        if (name.startsWith("blockcrack_")) return new EntityDiggingFX(world, x, y, z, vx, vy, vz, block, ids[1]).applyRenderColor(ids[1]);
        return new EntityBlockDustFX(world, x, y, z, vx, vy, vz, block, ids[1]).applyRenderColor(ids[1]);
    }

    /** The id and the damage (0 without one) of a cracking particle's name, or null when it is none. */
    static int[] ids(String name) {
        if (!name.startsWith("iconcrack_") && !name.startsWith("blockcrack_") && !name.startsWith("blockdust_")) return null;
        String[] parts = name.split("_");
        try {
            return new int[] {Integer.parseInt(parts[1]), parts.length > 2 ? Integer.parseInt(parts[2]) : 0};
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }
}
