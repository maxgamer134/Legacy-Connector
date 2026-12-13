package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.util.Collections;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.GoalTask;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.world.entity.ai.goal.TemptGoal;

/** MOD-SPECIFIC: runtime side of the Natura fixes ({@code loader/.../compat/ports/NaturaFixes}). */
public final class NaturaHooks {
    private NaturaHooks() {}

    /** HeatscarSpider.setDead: skip the babies on the client and when the spider is only removed (despawn, unload), not killed. */
    public static boolean skipDeathSpawn(World world, Object spider) {
        if (world == null || world.isRemote) return true;
        return spider instanceof EntityLivingBase living && living.getHealth() > 0.0F;
    }

    /** NaturaKama.getStrVsBlock: any leaves block, not only {@code Blocks.leaves}. */
    public static boolean isLeaves(Object block) {
        return block instanceof BlockLeaves || block instanceof Block b && b.getMaterial() == Material.leaves;
    }

    // ------------------------------------------------------------------ workbench

    /** Where a server-side workbench screen was opened: the world, the position and the block that stood there. */
    private record Bench(World world, int x, int y, int z, Block block) {}

    private static final Map<Object, Bench> BENCHES = Collections.synchronizedMap(new WeakHashMap<>());

    /** NGuiHandler.getServerGuiElement: remembers where the WorkbenchContainer it built belongs (1.7.10 gave it only the world). */
    public static Object workbenchAt(Object container, int x, int y, int z, World world) {
        if (container != null && world != null) BENCHES.put(container, new Bench(world, x, y, z, world.getBlock(x, y, z)));
        return container;
    }

    /**
     * WorkbenchContainer.canInteractWith (1.7.10: always true): vanilla's ContainerWorkbench rule, the workbench still there and the player
     * within 8 blocks of its centre. A screen with no known position (the client's copy) stays open; the server's closes it.
     */
    public static boolean workbenchUsable(Object container, EntityPlayer player) {
        Bench b = BENCHES.get(container);
        if (b == null || player == null) return true;
        if (b.world.getBlock(b.x, b.y, b.z) != b.block) return false;
        return player.getDistanceSq(b.x + 0.5D, b.y + 0.5D, b.z + 0.5D) <= 64.0D;
    }

    // ------------------------------------------------------------------ animals

    /**
     * Natura.spawnEvent: the tempt task of cows and sheep. 1.7.10 passed the whole {@code barleyFood} item (barley, flour, cotton,
     * sulfur, string...); the animals are fed barley only (the interact handler takes meta 0), so only barley tempts them.
     */
    public static EntityAIBase barleyTempt(EntityCreature creature, double speed, Item item, boolean scaredByPlayerMovement) {
        return new MetaTempt(creature, speed, item, 0, scaredByPlayerMovement);
    }

    /** EntityAITempt for one subtype of an item. */
    private static final class MetaTempt extends GoalTask {
        MetaTempt(EntityCreature entity, double speed, Item item, int meta, boolean scaredByPlayerMovement) {
            super(entity, 3, m -> new TemptGoal(m, speed, s -> {
                ItemStack stack = ItemStack.mcc$wrap(s);
                return item != null && stack != null && stack.getItem() == item && stack.getItemDamage() == meta;
            }, scaredByPlayerMovement));
        }
    }

    // ------------------------------------------------------------------ saplings and trees

    /** NSaplingBlock.updateTick: the grove's own clearing is skipped (it ran before the tree grew, so the tree found no sapling). */
    public static boolean keepGroveSapling(World world, int x, int y, int z, Block block, int meta, int flags) {
        return false;
    }

    /**
     * NSaplingBlock.growTree. A redwood (meta 0) grows only when 40 redwood saplings stand in the 7x7 around it; then every redwood
     * sapling in the 9x9 is used up (the grown one is replaced by the tree, or put back marked if it cannot grow), as the 1.7.10 grove
     * code meant. 1.7.10 grew a redwood from any single sapling (BlockSapling's tick and bone meal), and a full grove lost its saplings
     * before the marked one could grow. Every other kind grows as before.
     */
    public static void growSapling(Object sapling, World world, int x, int y, int z, Random random) {
        if (world != null && world.getBlock(x, y, z) == sapling && world.getBlockMetadata(x, y, z) % 8 == 0) {
            int grove = 0;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) if (redwoodSapling(world, sapling, x + dx, y, z + dz)) grove++;
            }
            if (grove < 40) return;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if ((dx != 0 || dz != 0) && redwoodSapling(world, sapling, x + dx, y, z + dz)) world.setBlock(x + dx, y, z + dz, Blocks.air, 0, 4);
                }
            }
        }
        Original.call(sapling, "growTree", world, x, y, z, random);
    }

    private static boolean redwoodSapling(World world, Object sapling, int x, int y, int z) {
        return world.getBlock(x, y, z) == sapling && world.getBlockMetadata(x, y, z) % 8 == 0;
    }

    /** Netherrack, soul sand or Natura's tainted soil. */
    private static boolean isNetherSoil(Block block) {
        return block != null && (block == Blocks.netherrack || block == Blocks.soul_sand || isTaintedSoil(block));
    }

    private static boolean isTaintedSoil(Block block) {
        return block.getClass().getName().equals("mods.natura.blocks.nether.TaintedSoil");
    }

    /** WhiteTreeGen.validTreeLocation: ghostwood stands on Nether soil (1.7.10 asked for a vanilla sapling's soil: grass or dirt). */
    public static boolean netherSoil(Block soil, IBlockAccess world, int x, int y, int z, ForgeDirection direction, IPlantable plant) {
        return isNetherSoil(soil);
    }

    /**
     * WhiteTreeGen.findGround (worldgen only; saplings grow where they stand): the first Nether soil with air above it, from the spawn
     * height down. 1.7.10 used the sakura search (grass or dirt from sea level + 64 down), which never finds ground in the Nether. With no
     * ground the start height comes back, where validTreeLocation turns the tree down.
     */
    public static int ghostwoodGround(Object gen, World world, int x, int y, int z) {
        int bottom = org.kylepitcock.legacyconnector.v1_7_10.bridge.BuildHeight.bottom(world);
        for (int h = y; h > bottom; h--) {
            if (isNetherSoil(world.getBlock(x, h - 1, z)) && world.isAirBlock(x, h, z)) return h;
        }
        return y;
    }

    /**
     * DarkwoodGen / FusewoodGen.generate, the soil check. The sapling is gone when the tree generates, so the soil was asked to sustain a
     * plains plant and only netherrack (named outright) passed: a sapling planted on soul sand or tainted soil, which the sapling allows,
     * never grew. A sapling's tree now grows on those too; worldgen keeps the 1.7.10 rule.
     */
    public static boolean saplingSoil(Block soil, IBlockAccess world, int x, int y, int z, ForgeDirection direction, IPlantable plant, Object gen) {
        if (soil == null) return false;
        if (soil.canSustainPlant(world, x, y, z, direction, plant)) return true;
        boolean worldgen = Boolean.TRUE.equals(Reflect.get(gen, "seekGround"));
        return !worldgen && (soil == Blocks.soul_sand || isTaintedSoil(soil));
    }

    /**
     * SaguaroBlock.canBlockStay. A fruit (meta 3-6, on the side of a trunk) stays while its trunk (meta 0) does; 1.7.10 only looked under
     * it, so a fruit over air fell off at the next neighbour update. Everything else: saguaro, sand or nothing underneath, as before.
     */
    public static boolean saguaroStays(Object saguaro, World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (world.getBlock(x, y, z) == saguaro && meta >= 3 && meta <= 6) {
            // the fruit grows from a trunk at x-1 (meta 5), z-1 (6), x+1 (3) or z+1 (4)
            int tx = x + (meta == 3 ? 1 : meta == 5 ? -1 : 0);
            int tz = z + (meta == 4 ? 1 : meta == 6 ? -1 : 0);
            return world.getBlock(tx, y, tz) == saguaro && world.getBlockMetadata(tx, y, tz) == 0;
        }
        Block below = world.getBlock(x, y - 1, z);
        return below == saguaro || below == Blocks.sand || below == null;
    }

    // ------------------------------------------------------------------ blaze rails

    /**
     * BlazeRailPowered.onMinecartPass. The powered rail, powered, pushes a cart 0.2 away from a solid block at the rail's end and speeds it
     * up (x1.2 below 0.2, else x1.05); unpowered it halves the speed. 1.7.10 pushed along the other axis (a sideways push the rail
     * cancelled). The activator rail activates the cart (a hopper cart locks, a TNT cart primes) as vanilla's does; 1.7.10's cart only
     * activated on {@code Blocks.activator_rail}.
     */
    public static void blazeRailPass(Object rail, World world, EntityMinecart cart, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean powered = meta >= 8;
        if (Boolean.TRUE.equals(Reflect.get(rail, "activator"))) {
            cart.onActivatorRailPass(x, y, z, powered);
            return;
        }
        double mx = Entity.mcc$get$motionX(cart);
        double mz = Entity.mcc$get$motionZ(cart);
        if (powered) {
            if (meta == 8) { // north-south
                if (world.getBlock(x, y, z - 1).isNormalCube()) mz += 0.2F;
                if (world.getBlock(x, y, z + 1).isNormalCube()) mz -= 0.2F;
            } else if (meta == 9) { // east-west
                if (world.getBlock(x - 1, y, z).isNormalCube()) mx += 0.2F;
                if (world.getBlock(x + 1, y, z).isNormalCube()) mx -= 0.2F;
            }
            mx *= Math.abs(mx) < 0.2D ? 1.2D : 1.05D;
            mz *= Math.abs(mz) < 0.2D ? 1.2D : 1.05D;
        } else {
            mx *= 0.5D;
            mz *= 0.5D;
        }
        Entity.mcc$set$motionX(cart, mx);
        Entity.mcc$set$motionZ(cart, mz);
    }
}
