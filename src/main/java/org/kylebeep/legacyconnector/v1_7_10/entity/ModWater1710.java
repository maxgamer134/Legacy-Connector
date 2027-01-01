package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * The water of 1.7.10 mods for the mods' own entities that are not alive (arrows, thrown things, items and all others). Such a block holds no fluid of the
 * modern game, which therefore never finds it; 1.7.10 went by the material ({@code Entity.handleWaterMovement}, {@code World.handleMaterialAcceleration}).
 * The answer decides what the entity's own update does in water: 0.8 of the motion is left to an arrow, a thrown thing and a fireball. What a living thing
 * and an entity of the game do in it stands in {@code bridge.MaterialWater1710}.
 */
public final class ModWater1710 {
    private ModWater1710() {}

    /** Whether the entity touches a mod's water, by the box {@code handleWaterMovement} looked in. */
    public static boolean touches(Entity legacy) {
        return look(legacy, null);
    }

    /** As {@link #touches}; the water also carries the entity along by its flow. */
    public static boolean carries(Entity legacy) {
        var flow = Vec3.createVectorHelper(0, 0, 0);
        if (!look(legacy, flow)) return false;
        if (flow.lengthVector() > 0 && legacy.mcc$entity.isPushedByFluid()) {
            flow = flow.normalize();
            legacy.mcc$entity.setDeltaMovement(legacy.mcc$entity.getDeltaMovement().add(flow.xCoord * 0.014D, flow.yCoord * 0.014D, flow.zCoord * 0.014D));
        }
        return true;
    }

    /** Items and orbs had a {@code handleWaterMovement} of their own: the flow took them along, and that was all water did to them. */
    public static boolean onlyPushed(Entity legacy) {
        return legacy instanceof EntityItem || legacy instanceof EntityXPOrb;
    }

    private static boolean look(Entity legacy, Vec3 flow) {
        if (legacy == null || legacy.mcc$entity == null || legacy instanceof EntityLivingBase) return false;
        World world = Entity.mcc$get$worldObj(legacy);
        if (world == null) return false;
        AxisAlignedBB box = Entity.mcc$get$boundingBox(legacy);
        // items and orbs looked in their whole box. For the others a box lower than 0.8 turns inside out here, so that a small thing is out of the water at some
        // heights of its cell: the original's arithmetic
        if (!onlyPushed(legacy)) box = box.expand(0.0D, -0.4000000059604645D, 0.0D).contract(0.001D, 0.001D, 0.001D);
        int x1 = Mth.floor(box.minX), x2 = Mth.floor(box.maxX + 1.0D), y1 = Mth.floor(box.minY), y2 = Mth.floor(box.maxY + 1.0D);
        int z1 = Mth.floor(box.minZ), z2 = Mth.floor(box.maxZ + 1.0D);
        if (y1 >= y2 || !world.checkChunksExist(x1, y1, z1, x2, y2, z2)) return false;
        var level = legacy.mcc$entity.level();
        var at = new BlockPos.MutableBlockPos();
        boolean found = false;
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    var state = level.getBlockState(at.set(x, y, z));
                    // a plant of the water material holds the game's water, which the game finds
                    if (!(state.getBlock() instanceof LegacyBlockAdapter a) || !(a.legacy() instanceof Block block) || block.getMaterial() != Material.water
                            || !state.getFluidState().isEmpty()) continue;
                    if (flow == null) return true;
                    found = true;
                    try {
                        block.velocityToAddToEntity(world, x, y, z, legacy, flow);
                    } catch (RuntimeException | LinkageError ignored) {
                        // a block without a flow
                    }
                }
            }
        }
        return found;
    }

    /** The bubbles an arrow, a thrown thing and a fireball left behind them in water. */
    public static void bubbles(Entity legacy) {
        World world = Entity.mcc$get$worldObj(legacy);
        if (!world.isRemote) return;
        double vx = Entity.mcc$get$motionX(legacy), vy = Entity.mcc$get$motionY(legacy), vz = Entity.mcc$get$motionZ(legacy);
        double x = Entity.mcc$get$posX(legacy) - vx * 0.25D, y = Entity.mcc$get$posY(legacy) - vy * 0.25D, z = Entity.mcc$get$posZ(legacy) - vz * 0.25D;
        for (int i = 0; i < 4; i++) world.spawnParticle("bubble", x, y, z, vx, vy, vz);
    }
}
