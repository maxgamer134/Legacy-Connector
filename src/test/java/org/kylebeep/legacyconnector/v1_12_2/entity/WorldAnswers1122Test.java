package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Enchantments;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What 1.12.2's world, blocks and stacks answered a mod where the present game's answer another thing. */
class WorldAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    public static class Solid extends EntityLiving {
        public Solid(World world) {
            super(world);
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBox() {
            return getEntityBoundingBox();
        }
    }

    public static class Walker extends EntityLiving {
        Entity met;

        public Walker(World world) {
            super(world);
        }

        @Override
        public AxisAlignedBB getCollisionBox(Entity other) {
            return other == met ? other.getEntityBoundingBox() : null;
        }
    }

    @Test
    void aSolidEntityIsInTheWay() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var solid = HostedMob1122.in(Solid.class, level);
        var walker = HostedMob1122.in(Walker.class, level);
        solid.mcc$entity.setPos(0.5D, 64.0D, 0.5D);
        walker.mcc$entity.setPos(0.5D, 64.0D, 0.5D);
        level.entities = new ArrayList<>(List.of(solid.mcc$entity, walker.mcc$entity));
        World world = WorldBridge1122.wrap(level);
        var here = new AxisAlignedBB(0, 64, 0, 1, 65, 1);
        assertEquals(1, world.getCollisionBoxes(walker, here).size());
        assertEquals(0, world.getCollisionBoxes(null, here).size(), "only an entity is stopped by entities");
        assertEquals(0, world.getCollisionBoxes(walker, new AxisAlignedBB(5, 64, 0, 6, 65, 1)).size());
        walker.met = solid;
        assertEquals(2, world.getCollisionBoxes(walker, here).size());
    }

    private static final IPlantable LILY = new IPlantable() {
        @Override
        public EnumPlantType getPlantType(IBlockAccess world, BlockPos pos) {
            return EnumPlantType.Water;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getPlant(IBlockAccess world, BlockPos pos) {
            return null;
        }
    };

    @Test
    void aWaterPlantStandsOnStillWater() {
        var still = Blocks.WATER.getDefaultState();
        var running = Blocks.WATER.getStateFromMeta(3);
        assertTrue(Blocks.WATER.canSustainPlant(still, null, BlockPos.ORIGIN, EnumFacing.UP, LILY));
        assertFalse(Blocks.WATER.canSustainPlant(running, null, BlockPos.ORIGIN, EnumFacing.UP, LILY));
    }

    /** Below 0.6 for armour's own chance, and always "saved" for the enchantment's. */
    private static final class Lucky extends Random {
        @Override
        public float nextFloat() {
            return 0.1F;
        }

        @Override
        public int nextInt(int bound) {
            return bound - 1;
        }
    }

    @Test
    void armourWearsInSpiteOfUnbreaking() {
        var helmet = new ItemStack(Items.IRON_HELMET);
        helmet.addEnchantment(Enchantments.UNBREAKING, 3);
        helmet.attemptDamageItem(5, new Lucky(), null);
        assertEquals(5, helmet.getItemDamage());
        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.addEnchantment(Enchantments.UNBREAKING, 3);
        pickaxe.attemptDamageItem(5, new Lucky(), null);
        assertEquals(0, pickaxe.getItemDamage());
    }

    /** 1.12.2 asks whether there is a stack at all before it wears it: one that is used up keeps its damage. */
    @Test
    void aStackOfNothingDoesNotWear() {
        var gone = new ItemStack(Items.IRON_SWORD, 0, 9);
        assertFalse(gone.isItemStackDamageable());
        gone.damageItem(2, null);
        assertEquals(9, gone.mcc$rawDamage());
        assertFalse(gone.attemptDamageItem(2, new Random(), null));
        var sword = new ItemStack(Items.IRON_SWORD, 1, 9);
        sword.damageItem(2, null);
        assertEquals(11, sword.getItemDamage());
    }

    @Test
    void aLineHitsWhatIsSelectedNotTheCollisionBox() throws ReflectiveOperationException {
        var blocks = new HashMap<net.minecraft.core.BlockPos, BlockState>();
        blocks.put(new net.minecraft.core.BlockPos(2, 64, 0), net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState());
        blocks.put(new net.minecraft.core.BlockPos(2, 70, 0), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState());
        World world = WorldBridge1122.wrap(BlocksLevel.of(blocks).withWorldData().withServer());
        assertNull(world.rayTraceBlocks(new Vec3d(0, 65.2D, 0.5D), new Vec3d(5, 65.2D, 0.5D), false, true, false), "over the fence");
        assertNotNull(world.rayTraceBlocks(new Vec3d(0, 64.9D, 0.5D), new Vec3d(5, 64.9D, 0.5D), false, true, false));
        assertNull(world.rayTraceBlocks(new Vec3d(0, 70.3D, 0.5D), new Vec3d(5, 70.3D, 0.5D), false, true, false), "grass has no box");
        assertNotNull(world.rayTraceBlocks(new Vec3d(0, 70.3D, 0.5D), new Vec3d(5, 70.3D, 0.5D), false, false, false));
    }
}
