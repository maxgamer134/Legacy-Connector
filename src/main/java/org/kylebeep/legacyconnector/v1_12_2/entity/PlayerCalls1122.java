package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockAnvil;
import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.block.BlockEnderChest;
import legacyconnector.v1_12_2.net.minecraft.block.BlockWorkbench;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.IMerchant;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.kylebeep.legacyconnector.core.PlayerCalls;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * The 1.12.2 methods the game called on a player: {@code displayGUIChest} for an inventory, {@code displayGui} for a crafting table, an anvil and an
 * enchanting table, {@code displayVillagerTradeGui}, {@code openGuiHorseInventory}, {@code openEditSign}, {@code displayGuiCommandBlock}, {@code isSpectator}.
 */
public final class PlayerCalls1122 implements PlayerCalls {
    private final EntityPlayer player;

    private PlayerCalls1122(EntityPlayer player) {
        this.player = player;
    }

    /** For a player of a mod's own class; null for the others, which override nothing. */
    public static PlayerCalls of(Entity legacy) {
        return legacy instanceof EntityPlayer p && !p.getClass().getName().startsWith("legacyconnector.") ? new PlayerCalls1122(p) : null;
    }

    private boolean own(String method, Class<?>... asked) {
        return Hosts1122.overrides(player.getClass(), method, asked);
    }

    @Override
    public boolean menu(MenuProvider window, Object clicked) {
        Object about = window instanceof BlockEntity || window instanceof net.minecraft.world.entity.Entity ? window : clicked;
        if (about instanceof net.minecraft.world.entity.Entity e) {
            Entity view = EntityBridge1122.wrap(e);
            if (!(view instanceof IMerchant merchant)) return view instanceof IInventory inventory && chest(inventory);
            if (!own("displayVillagerTradeGui", IMerchant.class)) return false;
            player.displayVillagerTradeGui(merchant);
            return true;
        }
        var at = about instanceof BlockEntity b ? b.getBlockPos() : about instanceof net.minecraft.core.BlockPos p ? p : null;
        World world = Entity.mcc$get$world(player);
        if (at == null || world == null) return false;
        BlockPos pos = BlockPos.mcc$of(at);
        Block block = world.getBlockState(pos).getBlock();
        if (block instanceof BlockWorkbench) return table(new BlockWorkbench.InterfaceCraftingTable(world, pos));
        if (block instanceof BlockAnvil) return table(new BlockAnvil.Anvil(world, pos));
        if (block instanceof BlockChest box) return chest(box.getLockableContainer(world, pos));
        if (block instanceof BlockEnderChest) return chest(player.getInventoryEnderChest());
        var tile = world.getTileEntity(pos);
        if (tile instanceof IInventory inventory) return chest(inventory);
        return tile instanceof IInteractionObject object && table(object);
    }

    private boolean chest(IInventory inventory) {
        if (inventory == null || !own("displayGUIChest", IInventory.class)) return false;
        player.displayGUIChest(inventory);
        return true;
    }

    private boolean table(IInteractionObject object) {
        if (!own("displayGui", IInteractionObject.class)) return false;
        player.displayGui(object);
        return true;
    }

    @Override
    public boolean horse(AbstractHorse horse) {
        if (!own("openGuiHorseInventory", legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse.class, IInventory.class)
                || !(EntityBridge1122.wrap(horse) instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse view)) return false;
        player.openGuiHorseInventory(view, new org.kylebeep.legacyconnector.v1_12_2.gui.ModernInventory1122(new org.kylebeep.legacyconnector.core.HorseSlots(horse)) {
            @Override
            public String getName() {
                return view.getName();
            }

            @Override
            public boolean hasCustomName() {
                return true;
            }
        });
        return true;
    }

    @Override
    public boolean sign(net.minecraft.core.BlockPos pos, SignBlockEntity sign) {
        if (!own("openEditSign", TileEntitySign.class) || !(Entity.mcc$get$world(player).getTileEntity(BlockPos.mcc$of(pos)) instanceof TileEntitySign view)) return false;
        player.openEditSign(view);
        return true;
    }

    @Override
    public boolean commandBlock(CommandBlockEntity block) {
        if (!own("displayGuiCommandBlock", TileEntityCommandBlock.class)
                || !(Entity.mcc$get$world(player).getTileEntity(BlockPos.mcc$of(block.getBlockPos())) instanceof TileEntityCommandBlock view)) return false;
        player.displayGuiCommandBlock(view);
        return true;
    }

    @Override
    public Boolean spectator() {
        return own("isSpectator") ? player.isSpectator() : null;
    }

    @Override
    public Boolean commandBlocks() {
        return own("canUseCommandBlock") || own("canUseCommand", int.class, String.class) ? player.canUseCommandBlock() : null;
    }
}
