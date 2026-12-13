package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cofh.api.energy.IEnergyContainerItem;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor;

/** MOD-SPECIFIC: runtime side of the Redstone Armory fixes ({@code loader/.../compat/ports/RedstoneArmoryFixes}). */
public final class RedstoneArmoryHooks {
    private static final ConcurrentHashMap<Class<?>, Field> DAMAGE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Method> USE_ENERGY = new ConcurrentHashMap<>();

    private RedstoneArmoryHooks() {}

    /** Gelid digger constructors: also set the Flux tool's own {@code damage}, the one its hit and attributes read. */
    public static void toolDamage(Object tool, int damage) {
        Field f = DAMAGE.computeIfAbsent(tool.getClass(), cls -> {
            for (Class<?> c = cls.getSuperclass(); c != null; c = c.getSuperclass()) {
                try {
                    Field found = c.getDeclaredField("damage");
                    if (found.getType() != int.class) continue;
                    found.setAccessible(true);
                    return found;
                } catch (NoSuchFieldException e) {
                    // look further up
                }
            }
            throw new IllegalStateException("no inherited damage field in " + cls.getName());
        });
        try {
            f.setInt(tool, damage);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Enderium armour: its own flux properties where the Flux armour returned the shared ones. */
    public static ISpecialArmor.ArmorProperties ownFlux(ISpecialArmor.ArmorProperties result, ISpecialArmor.ArmorProperties base,
            ISpecialArmor.ArmorProperties own) {
        return result == base && own != null ? own : result;
    }

    /** TileInvisible: the same-sized player box, centred on the block (it ran from the block's corner to +size). */
    public static AxisAlignedBB centredBox(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = (x2 - x1 - 1) / 2, dy = (y2 - y1 - 1) / 2, dz = (z2 - z1 - 1) / 2;
        return AxisAlignedBB.getBoundingBox(x1 - dx, y1 - dy, z1 - dz, x2 - dx, y2 - dy, z2 - dz);
    }

    /** Gelid pickaxe, sneaking: a plain break that still pays the tool's energy (unless creative). Returns false: the break goes on. */
    public static boolean sneakBreak(Object tool, ItemStack stack, EntityPlayer player) {
        if (player != null && !PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
            Method m = USE_ENERGY.computeIfAbsent(tool.getClass(), cls -> {
                for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
                    try {
                        Method found = c.getDeclaredMethod("useEnergy", ItemStack.class, boolean.class);
                        found.setAccessible(true);
                        return found;
                    } catch (NoSuchMethodException e) {
                        // look further up
                    }
                }
                throw new IllegalStateException("no useEnergy in " + cls.getName());
            });
            try {
                m.invoke(tool, stack, false);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return false;
    }

    /** Fluxed Potahoe: pays {@code cost} only when the hoe tilled (and not in creative). */
    public static boolean potahoePay(boolean tilled, Object hoe, ItemStack stack, EntityPlayer player, int cost) {
        if (tilled && hoe instanceof IEnergyContainerItem item && player != null
                && !PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
            item.extractEnergy(stack, cost, false);
        }
        return tilled;
    }

    /** Fluxed Potahoe onUpdate: an empty hoe held by a player becomes two baked potatoes, dropped when they do not fit. */
    public static void potahoeUpdate(Object hoe, ItemStack stack, World world, Entity holder, int slot, boolean held) {
        if (world == null || world.isRemote || !(hoe instanceof IEnergyContainerItem item) || !(holder instanceof EntityPlayer player)) return;
        if (item.getEnergyStored(stack) > 0) return;
        player.inventory.decrStackSize(slot, 1);
        PortHooks.give(player, new ItemStack(Items.baked_potato, 2));
    }

    /** Redstone boots: sets the block only where there is air. */
    public static boolean setIfAir(World world, int x, int y, int z, Block block) {
        return world.isAirBlock(x, y, z) && world.setBlock(x, y, z, block);
    }
}
