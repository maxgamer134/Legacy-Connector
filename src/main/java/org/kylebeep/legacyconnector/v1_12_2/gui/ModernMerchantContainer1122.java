package org.kylebeep.legacyconnector.v1_12_2.gui;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerMerchant;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryMerchant;
import legacyconnector.v1_12_2.net.minecraft.entity.IMerchant;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import org.kylebeep.legacyconnector.core.OldTradingWindow;
import org.kylebeep.legacyconnector.mixin.MerchantMenuAccess1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.PlayerGuis1122;

/**
 * An open trading screen's menu as 1.12.2's {@link ContainerMerchant}: its merchant is the villager (or the mod's own trader), its inventory the
 * modern payment and result slots. Slots and clicks are the modern menu's.
 */
public class ModernMerchantContainer1122 extends ContainerMerchant implements ModernMenuView1122 {
    private final MerchantMenu modern;

    ModernMerchantContainer1122(MerchantMenu modern) {
        this(modern, merchantOf(modern));
    }

    private ModernMerchantContainer1122(MerchantMenu modern, IMerchant merchant) {
        super(merchant, new Trades(modern, merchant));
        this.modern = modern;
        this.windowId = modern.containerId;
        mcc$sync();
    }

    private static IMerchant merchantOf(MerchantMenu menu) {
        Merchant trader = ((Object) menu) instanceof MerchantMenuAccess1122 a ? a.legacyconnector$trader() : null;
        if (trader instanceof PlayerGuis1122.Merchant own) return own.legacy();
        if (trader instanceof net.minecraft.world.entity.Entity e && EntityBridge1122.wrap(e) instanceof IMerchant m) return m;
        return new Remote(menu, trader);
    }

    @Override
    public void setCurrentRecipeIndex(int index) {
        modern.setSelectionHint(index);
    }

    @Override
    public AbstractContainerMenu mcc$modern() {
        return modern;
    }

    @Override
    public void mcc$sync() {
        MenuParts1122.addSlots(this, modern, null);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return ModernMenuView1122.canInteract(modern, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return ModernMenuView1122.transfer(modern, player, index);
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickType, EntityPlayer player) {
        return ModernMenuView1122.click(this, modern, slotId, dragType, clickType, player);
    }

    @Override
    public void detectAndSendChanges() {
        modern.broadcastChanges();
        if (!listeners.isEmpty()) {
            mcc$sync();
            super.detectAndSendChanges();
        }
    }

    @Override
    public void mcc$tickListeners() {
        if (!listeners.isEmpty()) detectAndSendChanges();
    }

    @Override
    public void mcc$oldScreen(boolean open) {
        for (int i = 0; i < Math.min(OldTradingWindow.SLOTS, inventorySlots.size()); i++) {
            var slot = inventorySlots.get(i);
            slot.xPos = open ? OldTradingWindow.x(i) : modern.slots.get(i).x;
            slot.yPos = open ? OldTradingWindow.y(i) : modern.slots.get(i).y;
        }
    }

    /** The modern menu gives back what lies in it. */
    @Override
    public void onContainerClosed(EntityPlayer player) {
    }

    /** The modern menu works out the result. */
    @Override
    public void onCraftMatrixChanged(IInventory inventoryIn) {
    }

    /** The payment slots and the result of the modern menu. */
    private static final class Trades extends InventoryMerchant {
        private final MerchantMenu menu;
        private final ModernInventory1122 view;
        private int selected;

        Trades(MerchantMenu menu, IMerchant merchant) {
            super(null, merchant);
            this.menu = menu;
            this.view = ModernInventory1122.of(menu.slots.get(0).container);
        }

        @Override
        public boolean isEmpty() {
            return view.isEmpty();
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return view.getStackInSlot(index);
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            return view.decrStackSize(index, count);
        }

        @Override
        public ItemStack removeStackFromSlot(int index) {
            return view.removeStackFromSlot(index);
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            view.setInventorySlotContents(index, stack);
        }

        @Override
        public void clear() {
            view.clear();
        }

        @Override
        public void resetRecipeAndSlots() {
            view.markDirty();
        }

        @Override
        public void setCurrentRecipeIndex(int index) {
            selected = index;
            menu.setSelectionHint(index);
        }

        /** The trade whose result lies in the result slot (the selected one first), or null. */
        @Override
        public MerchantRecipe getCurrentRecipe() {
            var a = menu.slots.get(0).getItem();
            var b = menu.slots.get(1).getItem();
            var offers = menu.getOffers();
            if (a.isEmpty() || menu.slots.get(2).getItem().isEmpty()) return null;
            var offer = offers.getRecipeFor(a, b, selected);
            return offer == null ? null : MerchantRecipe.mcc$of(offer);
        }
    }

    /** A trader without a legacy object: a client's (it only knows the offers sent), or another mod's. */
    private record Remote(MerchantMenu menu, Merchant trader) implements IMerchant {
        @Override
        public void setCustomer(EntityPlayer player) {
        }

        @Override
        public EntityPlayer getCustomer() {
            var p = trader == null ? null : trader.getTradingPlayer();
            return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
        }

        @Override
        public MerchantRecipeList getRecipes(EntityPlayer player) {
            MerchantRecipeList list = new MerchantRecipeList();
            for (var offer : menu.getOffers()) list.add(MerchantRecipe.mcc$of(offer));
            return list;
        }

        @Override
        public void setRecipes(MerchantRecipeList recipes) {
        }

        @Override
        public void useRecipe(MerchantRecipe recipe) {
        }

        @Override
        public void verifySellingItem(ItemStack stack) {
        }

        @Override
        public ITextComponent getDisplayName() {
            return new TextComponentString("");
        }

        @Override
        public World getWorld() {
            EntityPlayer player = getCustomer();
            return player == null ? null : player.getEntityWorld();
        }

        @Override
        public BlockPos getPos() {
            EntityPlayer player = getCustomer();
            return player == null ? BlockPos.ORIGIN : player.getPosition();
        }
    }
}
