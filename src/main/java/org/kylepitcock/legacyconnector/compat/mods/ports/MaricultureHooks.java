package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** MOD-SPECIFIC: runtime side of the Mariculture fixes ({@code loader/.../compat/ports/MaricultureFixes}). */
public final class MaricultureHooks {
    private MaricultureHooks() {}

    // ------------------------------------------------------------------ items and players

    /** One item of {@code stack} (the oyster took a copy of the whole held stack while the player lost one). */
    public static ItemStack copyOne(ItemStack stack) {
        if (stack == null) return null;
        ItemStack one = stack.copy();
        ItemStack.mcc$set$stackSize(one, 1);
        return one;
    }

    /** Uses one item of the stack the player holds, unless in creative mode. */
    public static void useOne(EntityPlayer player, ItemStack stack) {
        if (stack == null || player != null && legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return;
        ItemStack.mcc$set$stackSize(stack, ItemStack.mcc$get$stackSize(stack) - 1);
    }

    /** ItemBottle.onEaten: the drink's own empty bottle (the heat-resistant bottle came back as a glass bottle). */
    public static ItemStack emptyBottle(Object bottle, ItemStack drunk) {
        ItemStack back = bottle instanceof Item item && drunk != null ? item.getContainerItem(drunk) : null;
        return back != null ? back : new ItemStack(Items.glass_bottle);
    }

    /** Missing icons of the 1.7.10 jar: walleye, pike and stickleback use the cod's art, the aquascum upgrade the filter's. */
    public static String icon(String name) {
        if (name == null) return null;
        return switch (name) {
            case "mariculture:fish/walleye", "mariculture:fish/pike", "mariculture:fish/stickleback" -> "mariculture:fish/cod";
            case "mariculture:upgrades/aquascum" -> "mariculture:upgrades/filter";
            default -> name;
        };
    }

    /** The slots of a tile, 0 to {@code size - 1} (the fish tank's list missed slot 3). */
    public static int[] allSlots(int size) {
        int[] out = new int[Math.max(0, size)];
        for (int i = 0; i < out.length; i++) out[i] = i;
        return out;
    }

    // ------------------------------------------------------------------ fish effects

    /** FishElectricRay.affectWorld: a side with no RF receiver is skipped (it threw on the null handler). */
    public static boolean canConnect(Object handler, Object side) {
        if (handler == null || side == null) return false;
        return Boolean.TRUE.equals(Reflect.call(handler, "canConnectEnergy", side.getClass(), side));
    }

    /**
     * FishClown.affectWorld: spawns the animal it picked (1.7.10 made a cow, sheep or pig and threw it away, so only horses and
     * chickens came out) and does nothing when the feeder sees no water block (it threw).
     */
    public static void clownAffect(Object fish, World world, int x, int y, int z, ArrayList<?> coords) {
        if (world == null || coords == null || coords.isEmpty()) return;
        Random rand = world.rand;
        if (rand.nextInt(10) != 0) return;
        if (count(fish, world, coords) >= 10) return;
        Object pos = coords.get(rand.nextInt(coords.size()));
        EntityAnimal animal;
        if (rand.nextInt(5) == 0) animal = new EntityCow(world);
        else if (rand.nextInt(5) == 0) animal = new EntitySheep(world);
        else if (rand.nextInt(5) == 0) animal = new EntityPig(world);
        else if (rand.nextInt(6) == 0) animal = new EntityHorse(world);
        else animal = new EntityChicken(world);
        animal.setPosition(coord(pos, "x") + 0.5, coord(pos, "y") + 0.5, coord(pos, "z") + 0.5);
        world.spawnEntityInWorld(animal);
    }

    private static int count(Object fish, World world, ArrayList<?> coords) {
        for (Class<?> c = fish.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod("getCount", Class.class, World.class, ArrayList.class);
                m.setAccessible(true);
                return (Integer) m.invoke(fish, EntityAnimal.class, world, coords);
            } catch (NoSuchMethodException e) {
                // superclass
            } catch (ReflectiveOperationException e) {
                return Integer.MAX_VALUE;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static int coord(Object pos, String name) {
        return (Integer) Reflect.get(pos, name);
    }

    // ------------------------------------------------------------------ machines

    /** TileSifter: what did not fit in the storage upgrade's slots drops above the sifter instead of vanishing. */
    public static boolean sifterOverflow(boolean stored, Object sifter, ItemStack rest) {
        if (stored || rest == null || ItemStack.mcc$get$stackSize(rest) <= 0 || !(sifter instanceof TileEntity tile)) return stored;
        World world = tile.worldObj;
        if (world == null || world.isRemote) return stored;
        EntityItem item = new EntityItem(world, tile.xCoord + 0.5, tile.yCoord + 1.2, tile.zCoord + 0.5, rest);
        world.spawnEntityInWorld(item);
        return true;
    }

    /** TileSifter.canExtractItem: the master's storage upgrade counts for every part (the other half read its own, never set). */
    public static boolean sifterHasInventory(Object sifter) {
        Object master = noArg(sifter, "getMaster");
        Object owner = master != null ? master : sifter;
        return Boolean.TRUE.equals(Reflect.get(owner, "hasInventory"));
    }

    private static Object noArg(Object self, String name) {
        for (Class<?> c = self.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(self);
            } catch (NoSuchMethodException e) {
                // superclass
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }
        return null;
    }

    /** Ritual of the Blood River: when each master stone last refreshed its incubator bonus, and in which world. */
    private static final Map<Object, Object[]> BLOOD_RIVER = Collections.synchronizedMap(new WeakHashMap<>());

    public static void bloodRiverTouch(Object modifier, World world) {
        if (modifier != null && world != null) BLOOD_RIVER.put(modifier, new Object[] {new WeakReference<>(world), world.getTotalWorldTime()});
    }

    /** The +3 lasts only while the ritual keeps refreshing it (every 20 ticks); 1.7.10 kept it after the ritual stopped. */
    public static boolean bloodRiverActive(Object modifier) {
        if (!Boolean.TRUE.equals(Reflect.get(modifier, "isActive"))) return false;
        Object[] seen = BLOOD_RIVER.get(modifier);
        if (seen == null || !(((WeakReference<?>) seen[0]).get() instanceof World world)) return false;
        return world.getTotalWorldTime() - (Long) seen[1] <= 60;
    }

    // ------------------------------------------------------------------ world

    /** WorldGenGas: a pocket that replaced nothing places no gas-sand marker (1.7.10 put it at x 0, z 0). */
    public static int gasTop(World world, int x, int z) {
        if (x == 0 && z == 0) return 0; // no pocket: the marker is skipped by gasMarker, and the far column is never read
        return world.getTopSolidOrLiquidBlock(x, z);
    }

    public static boolean gasMarker(World world, int x, int y, int z, Block block, int meta, int flags) {
        if (x == 0 && z == 0) return false;
        return world.setBlock(x, y, z, block, meta, flags);
    }

    /**
     * BlockCoral.updateKelp: the stalk grows with its top on top (1.7.10 put a middle piece above the old top, which then had no
     * support) and only into water.
     */
    public static void kelpGrow(Random rand, int chance, Object kelp, World world, int x, int y, int z) {
        if (rand.nextInt(Math.max(1, chance)) != 0 || !(kelp instanceof Block block)) return;
        if (world.getBlock(x, y + 1, z) != Blocks.water || world.getBlock(x, y + 2, z) != Blocks.water) return;
        world.setBlock(x, y + 1, z, block, 1, 2);
        world.setBlockMetadataWithNotify(x, y, z, 0, 2);
    }

    /**
     * BlockCoral.updateMoss: a kelp middle on mossy cobblestone or mossy stone bricks turns a nearby submerged cobblestone or stone
     * brick mossy (1.7.10 read blocks around the world origin and rewrote only its own block, so moss never spread).
     */
    public static void kelpMoss(Random rand, int chance, World world, int x, int y, int z) {
        if (rand.nextInt(Math.max(1, chance)) != 0) return;
        Block below = world.getBlock(x, y - 1, z);
        if (below != Blocks.mossy_cobblestone && !(below == Blocks.stonebrick && world.getBlockMetadata(x, y - 1, z) == 1)) return;
        int tx = x + rand.nextInt(8) - 4;
        int tz = z + rand.nextInt(8) - 4;
        if (!world.blockExists(tx, y - 1, tz) || world.getBlock(tx, y, tz).getMaterial() != Material.water) return;
        Block target = world.getBlock(tx, y - 1, tz);
        if (target == Blocks.cobblestone) world.setBlock(tx, y - 1, tz, Blocks.mossy_cobblestone);
        else if (target == Blocks.stonebrick && world.getBlockMetadata(tx, y - 1, tz) == 0) world.setBlockMetadataWithNotify(tx, y - 1, tz, 1, 2);
    }

    /**
     * BlockCoral.onNeighborBlockChange: a plant keeps to its own support rules, kelp (meta 0 and 1) to the kelp rules and coral to the coral
     * rules. 1.7.10 picked the rule by the meta of the block below, so coral on a meta-0 block (gravel, a kelp stalk) was held by the kelp
     * rules. Takes both rules' verdicts for the block below.
     */
    public static boolean coralSupport(boolean kelpRule, boolean coralRule, World world, int x, int y, int z) {
        return world.getBlockMetadata(x, y, z) <= 1 ? kelpRule : coralRule;
    }

    private static final java.util.concurrent.ConcurrentHashMap<Class<?>, java.util.Optional<java.lang.reflect.Method>> CORAL_RULE =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * WorldGenReef.generate: a reef coral is placed only where coral can stand (1.7.10 put some on gravel or dirt, where it popped off on the
     * next block update once each plant keeps to its own rules). Returns what {@code World.setBlock} returns.
     */
    public static boolean reefCoral(World world, int x, int y, int z, Block coral, int meta, int flags) {
        if (world == null || coral == null) return false;
        java.lang.reflect.Method rule = CORAL_RULE.computeIfAbsent(coral.getClass(), cls -> {
            try {
                return java.util.Optional.of(cls.getMethod("canSustainCoral", Block.class, int.class));
            } catch (NoSuchMethodException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
        if (rule != null) {
            try {
                if (!Boolean.TRUE.equals(rule.invoke(null, world.getBlock(x, y - 1, z), world.getBlockMetadata(x, y - 1, z)))) return false;
            } catch (ReflectiveOperationException e) {
                // place as 1.7.10 did
            }
        }
        return world.setBlock(x, y, z, coral, meta, flags);
    }
}
