package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockAnvil;
import legacyconnector.v1_7_10.net.minecraft.block.BlockChest;
import legacyconnector.v1_7_10.net.minecraft.block.BlockEnderChest;
import legacyconnector.v1_7_10.net.minecraft.block.BlockWorkbench;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.IMerchant;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartHopper;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.kylebeep.legacyconnector.core.PlayerCalls;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The 1.7.10 methods the game called on a player to open a window: one for each of its blocks, carts, merchants and the horse. */
public final class PlayerCalls1710 implements PlayerCalls {
    private final EntityPlayer player;

    private PlayerCalls1710(EntityPlayer player) {
        this.player = player;
    }

    /** For a player of a mod's own class; null for the others, which override nothing. */
    public static PlayerCalls of(Entity legacy) {
        return legacy instanceof EntityPlayer p && !p.getClass().getName().startsWith("legacyconnector.") ? new PlayerCalls1710(p) : null;
    }

    private boolean own(String method, Class<?>... asked) {
        return LegacyHosts.overrides(player.getClass(), method, asked);
    }

    /** Runs the call when the mod's class has the method. */
    private boolean show(String method, Class<?> asked, Runnable call) {
        if (!own(method, asked)) return false;
        call.run();
        return true;
    }

    private boolean at(String method, Runnable call) {
        if (!own(method, int.class, int.class, int.class)) return false;
        call.run();
        return true;
    }

    private boolean chest(IInventory inventory) {
        return inventory != null && show("displayGUIChest", IInventory.class, () -> player.displayGUIChest(inventory));
    }

    @Override
    public boolean menu(MenuProvider window, Object clicked) {
        Object about = window instanceof BlockEntity || window instanceof net.minecraft.world.entity.Entity ? window : clicked;
        if (about instanceof net.minecraft.world.entity.Entity e) {
            Entity view = EntityBridge.wrap(e);
            if (view instanceof EntityMinecartHopper cart) {
                return show("displayGUIHopperMinecart", EntityMinecartHopper.class, () -> player.displayGUIHopperMinecart(cart));
            }
            if (!(view instanceof IMerchant merchant)) return view instanceof IInventory inventory && chest(inventory);
            if (!own("displayGUIMerchant", IMerchant.class, String.class)) return false;
            player.displayGUIMerchant(merchant, e.hasCustomName() ? org.kylebeep.legacyconnector.core.LegacyText.of(e.getCustomName()) : "");
            return true;
        }
        var pos = about instanceof BlockEntity b ? b.getBlockPos() : about instanceof net.minecraft.core.BlockPos p ? p : null;
        World world = Entity.mcc$get$worldObj(player);
        if (pos == null || world == null) return false;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        Block block = world.getBlock(x, y, z);
        if (block instanceof BlockWorkbench) return at("displayGUIWorkbench", () -> player.displayGUIWorkbench(x, y, z));
        if (block instanceof BlockAnvil) return at("displayGUIAnvil", () -> player.displayGUIAnvil(x, y, z));
        if (block instanceof BlockChest box) return chest(box.getInventory(world, x, y, z));
        if (block instanceof BlockEnderChest) return chest(player.getInventoryEnderChest());
        return tile(world.getTileEntity(x, y, z), x, y, z);
    }

    private boolean tile(TileEntity tile, int x, int y, int z) {
        if (tile instanceof TileEntityEnchantmentTable table) {
            if (!own("displayGUIEnchantment", int.class, int.class, int.class, String.class)) return false;
            player.displayGUIEnchantment(x, y, z, table.func_145921_b() ? table.func_145919_a() : null);
            return true;
        }
        if (tile instanceof TileEntityFurnace t) return show("func_146101_a", TileEntityFurnace.class, () -> player.func_146101_a(t));
        if (tile instanceof TileEntityBrewingStand t) return show("func_146098_a", TileEntityBrewingStand.class, () -> player.func_146098_a(t));
        if (tile instanceof TileEntityDispenser t) return show("func_146102_a", TileEntityDispenser.class, () -> player.func_146102_a(t));
        if (tile instanceof TileEntityHopper t) return show("func_146093_a", TileEntityHopper.class, () -> player.func_146093_a(t));
        if (tile instanceof TileEntityBeacon t) return show("func_146104_a", TileEntityBeacon.class, () -> player.func_146104_a(t));
        return tile instanceof IInventory inventory && chest(inventory);
    }

    @Override
    public boolean horse(AbstractHorse horse) {
        if (!own("displayGUIHorse", EntityHorse.class, IInventory.class) || !(EntityBridge.wrap(horse) instanceof EntityHorse view)) return false;
        player.displayGUIHorse(view, new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile(new org.kylebeep.legacyconnector.core.HorseSlots(horse)) {
            @Override
            public String getInventoryName() {
                return view.getCommandSenderName();
            }

            @Override
            public boolean hasCustomInventoryName() {
                return true;
            }
        });
        return true;
    }

    @Override
    public boolean sign(net.minecraft.core.BlockPos pos, SignBlockEntity sign) {
        TileEntity view = Entity.mcc$get$worldObj(player).getTileEntity(pos.getX(), pos.getY(), pos.getZ());
        return view != null && show("displayGUIEditSign", TileEntity.class, () -> player.displayGUIEditSign(view));
    }

    /** 1.7.10's block opened it through the same method as a sign ({@code func_146100_a}). */
    @Override
    public boolean commandBlock(CommandBlockEntity block) {
        var pos = block.getBlockPos();
        if (!(Entity.mcc$get$worldObj(player).getTileEntity(pos.getX(), pos.getY(), pos.getZ())
                instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock view)) return false;
        return show("displayGUIEditSign", TileEntity.class, () -> player.displayGUIEditSign(view));
    }

    /** 1.7.10 has no spectators. */
    @Override
    public Boolean spectator() {
        return null;
    }

    /** 1.7.10's command block asked nobody: it called the player's method. */
    @Override
    public Boolean commandBlocks() {
        return own("displayGUIEditSign", TileEntity.class) ? true : null;
    }
}
