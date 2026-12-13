package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BuildHeight;

/** MOD-SPECIFIC: runtime side of the Hardcore Ender Expansion fixes ({@code loader/.../compat/ports/HardcoreEnderExpansionFixes}). */
public final class HardcoreEnderExpansionHooks {
    private HardcoreEnderExpansionHooks() {}

    // ------------------------------------------------------------------ Death flower

    /** The enderman limit of the current spawn step, rolled at its first attempt (the server thread runs one step at a time). */
    private static final ThreadLocal<int[]> DEATH_FLOWER_ROLL = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * BlockDeathFlower.updateFlowerLogic: the random part of the limit {@code decay / 3 + rand(decay / 2)}, rolled once per spawn step.
     * 1.7.10 rolled it again at every attempt.
     */
    public static int deathFlowerRoll(java.util.Random random, int bound, int attempt) {
        int[] roll = DEATH_FLOWER_ROLL.get();
        if (attempt == 0) roll[0] = random.nextInt(bound);
        return roll[0];
    }

    // ------------------------------------------------------------------ Charms

    /** Charm of Agility: the speed bonus is the summed (spd - 1) of the active charms (1.15 gives +15%). */
    public static float charmSpeedBonus(float[] values) {
        float sum = 0.0F;
        for (float v : values) sum += v - 1.0F;
        return sum;
    }

    /** Charm of Digestive Recover: heals value x hunger bars (nutrition / 2) for every active charm. */
    public static float charmDigestive(float[] values, float nutrition) {
        float sum = 0.0F;
        for (float v : values) sum += v * nutrition / 2.0F;
        return sum;
    }

    // ------------------------------------------------------------------ Ender Eye, Ender Demon

    /** EntityMiniBossEnderEye.readEntityFromNBT: the saved sleep state; an eye saved before the fix (no key) sleeps, as a new one does. */
    public static boolean eyeAsleep(NBTTagCompound tag) {
        return tag == null || !tag.hasKey("Asleep") || tag.getBoolean("Asleep");
    }

    /** EntityBossEnderDemon.onDeathUpdate: the death counter runs on the client too (the server counts it in the mod's own code). */
    public static void demonClientDeathTick(Object self) {
        if (!(self instanceof EntityLivingBase demon)) return;
        World world = Entity.mcc$get$worldObj(demon);
        if (world == null || !world.isRemote) return;
        EntityLivingBase.mcc$set$deathTime(demon, EntityLivingBase.mcc$get$deathTime(demon) + 1);
    }

    // ------------------------------------------------------------------ Dragon egg, energy release

    /**
     * BlockDragonEggCustom.teleportNearby: the material of a candidate spot, or rock for a spot outside the world's build height or past its
     * border, so the egg never teleports where it cannot be placed (1.7.10 deleted it there).
     */
    public static Material eggSpotMaterial(Object pos, IBlockAccess world) {
        int x = (Integer) Reflect.get(pos, "x"), y = (Integer) Reflect.get(pos, "y"), z = (Integer) Reflect.get(pos, "z");
        if (y < BuildHeight.bottom(world) || y > BuildHeight.lastY(world)) return Material.rock;
        if (world instanceof World w && w.mcc$liveLevel() != null && !w.mcc$liveLevel().getWorldBorder().isWithinBounds(new net.minecraft.core.BlockPos(x, y, z))) {
            return Material.rock;
        }
        return world.getBlock(x, y, z).getMaterial();
    }

    /**
     * EntityBlockFallingDragonEgg.onUpdate, before the egg is set where it landed: a block there that the egg cannot simply replace (a
     * torch, a slab, a rail) is broken with its drops, as a player breaking it would get them. 1.7.10 overwrote it without a drop.
     */
    public static void eggLanding(Object pos, World world) {
        if (pos == null || world == null || world.isRemote) return;
        if (!(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        int x = (Integer) Reflect.get(pos, "x"), y = (Integer) Reflect.get(pos, "y"), z = (Integer) Reflect.get(pos, "z");
        var at = new net.minecraft.core.BlockPos(x, y, z);
        if (!level.isInWorldBounds(at)) return;
        var state = level.getBlockState(at);
        if (state.isAir() || state.canBeReplaced() || state.is(net.minecraft.world.level.block.Blocks.DRAGON_EGG)
                || state.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON) || state.getDestroySpeed(level, at) < 0.0F) return;
        if (world.getBlock(x, y, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.dragon_egg) return;
        level.destroyBlock(at, true);
    }

    /** EnergyChunkData.onUpdate: the released corrupted energy goes only into air (the spot is now in the chunk itself, not near the origin). */
    public static boolean energyRelease(Object pos, World world, Block block, int meta) {
        int x = (Integer) Reflect.get(pos, "x"), y = (Integer) Reflect.get(pos, "y"), z = (Integer) Reflect.get(pos, "z");
        if (world == null || !world.isAirBlock(x, y, z)) return false;
        return world.setBlock(x, y, z, block, meta, 3);
    }

    // ------------------------------------------------------------------ Scorching Pickaxe

    /** canHarvestBlock: also every block a pickaxe mines (1.7.10 Forge knew the pickaxe level of only some blocks). */
    public static boolean scorchingHarvest(boolean original, Block block) {
        if (original || block == null) return original;
        try {
            var modern = BlockBridge.modernBlock(block);
            return modern != null && modern.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** getDigSpeed: ravaged smooth and glowing bricks mine at 16x, like ravaged bricks. */
    public static float scorchingSpeed(float original, Block block, Block smooth, Block glow) {
        return block != null && (block == smooth || block == glow) ? 16.0F : original;
    }

    // ------------------------------------------------------------------ Enhanced brewing stand

    /** decrStackSize: takes {@code amount} from the slot and leaves the rest (1.7.10 took the whole stack). */
    public static ItemStack brewingDecr(Object self, int slot, int amount) {
        if (!(self instanceof IInventory inv)) return null;
        ItemStack stack = inv.getStackInSlot(slot);
        if (stack == null) return null;
        if (ItemStack.mcc$get$stackSize(stack) <= amount) {
            inv.setInventorySlotContents(slot, null);
            inv.markDirty();
            return stack;
        }
        ItemStack part = stack.splitStack(amount);
        if (ItemStack.mcc$get$stackSize(stack) <= 0) inv.setInventorySlotContents(slot, null);
        inv.markDirty();
        return part;
    }

    /** isItemValidForSlot: the powder slot (4) takes only end powder, as in the GUI (the vanilla check let potions and bottles in). */
    public static boolean brewingSlotValid(boolean original, int slot, ItemStack stack, Item endPowder) {
        if (slot == 4) return stack != null && stack.getItem() == endPowder;
        return original;
    }
}
