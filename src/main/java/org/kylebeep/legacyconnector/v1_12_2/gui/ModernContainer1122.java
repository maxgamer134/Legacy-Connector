package org.kylebeep.legacyconnector.v1_12_2.gui;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.kylebeep.legacyconnector.core.MenuViews;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * A modern menu (the player's inventory, a chest, a villager's trades) as a 1.12.2 {@link Container}: the same slots in the same order and
 * GUI positions, each a {@link ViewSlot} over the modern slot. Legacy GUIs built over the player's inventory ({@code GuiInventory}) and the
 * legacy stand-ins of the game's container screens use it; clicks go through the player's modern menu, as 1.12's went through
 * {@code player.openContainer}.
 */
public class ModernContainer1122 extends Container implements ModernMenuView1122 {
    private final AbstractContainerMenu modern;

    protected ModernContainer1122(AbstractContainerMenu modern) {
        this.modern = modern;
        this.windowId = modern.containerId;
        mcc$sync();
    }

    /**
     * The view of a modern menu (one per menu). The player's inventory menu is a {@code ContainerPlayer} as in 1.12 (mods cast
     * {@code GuiInventory.inventorySlots} to it: the Galacticraft tab API Techguns ships read its crafting grid and failed, leaving no tabs).
     */
    public static Container of(AbstractContainerMenu modern) {
        if (modern == null) return null;
        ModernMenuView1122 view = (ModernMenuView1122) MenuViews.get(modern, MenuViews.V1_12_2);
        if (view == null) MenuViews.put(modern, MenuViews.V1_12_2, view = create(modern));
        view.mcc$sync();
        return (Container) view;
    }

    /** Gives a container of a mod-visible class the slots the menu has now. */
    public static void follow(Container view, AbstractContainerMenu menu) {
        MenuParts1122.addSlots(view, menu, null);
    }

    /** The game's own containers mods test for by class keep that class: {@code player.openContainer instanceof ContainerMerchant}. */
    private static ModernMenuView1122 create(AbstractContainerMenu modern) {
        if (modern instanceof net.minecraft.world.inventory.InventoryMenu m) return new ModernPlayerContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.ChestMenu m) return new ModernChestContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.CraftingMenu m) return new ModernWorkbenchContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.MerchantMenu m) return new ModernMerchantContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.AbstractFurnaceMenu m) return new ModernFurnaceContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.AnvilMenu m) return new ModernRepairContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.EnchantmentMenu m) return new ModernEnchantmentContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.BrewingStandMenu m) return new ModernBrewingContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.BeaconMenu m) return new ModernBeaconContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.HopperMenu m) return new ModernHopperContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.DispenserMenu m) return new ModernDispenserContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.ShulkerBoxMenu m) return new ModernShulkerBoxContainer1122(m);
        if (modern instanceof net.minecraft.world.inventory.HorseInventoryMenu m) {
            ModernMenuView1122 horse = ModernHorseContainer1122.of(m);
            if (horse != null) return horse;
        }
        return new ModernContainer1122(modern);
    }

    @Override
    public AbstractContainerMenu mcc$modern() {
        return modern;
    }

    @Override
    public void mcc$sync() {
        MenuParts1122.addSlots(this, modern, null);
    }

    private static net.minecraft.world.entity.player.Player modern(EntityPlayer player) {
        return ModernMenuView1122.modern(player);
    }

    /** The modern menu works out the result. */
    @Override
    public void onCraftMatrixChanged(IInventory inventoryIn) {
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
    public boolean enchantItem(EntityPlayer player, int id) {
        return ModernMenuView1122.button(modern, player, id);
    }

    @Override
    public void detectAndSendChanges() {
        modern.broadcastChanges();
        // legacy listeners added to the player's container (inventoryContainer.addListener) hear about changed slots, as 1.12's did
        if (!listeners.isEmpty()) {
            mcc$sync();
            super.detectAndSendChanges();
        }
    }

    @Override
    public void mcc$tickListeners() {
        if (!listeners.isEmpty()) detectAndSendChanges();
    }

    /** The per-tick call of a server player's open menu: runs {@link #detectAndSendChanges} when a legacy mod listens on its view. */
    public static void mcc$tickListeners(AbstractContainerMenu menu) {
        if (menu == null || menu instanceof LegacyMenu1122) return;
        if (MenuViews.get(menu, MenuViews.V1_12_2) instanceof ModernMenuView1122 view) view.mcc$tickListeners();
    }

    /**
     * The per-tick call of a server player. 1.12.2's player listened to each container it opened and to its own; with a coremod hook on changed slots it does
     * here too, so that the hook hears of the game's own menus.
     */
    public static void mcc$tickListeners(net.minecraft.server.level.ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.CONTAINER_CHANGE;
        if (site.listed() && menu != null && !(menu instanceof LegacyMenu1122) && site.active()
                && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IContainerListener self) {
            Container view = of(menu);
            if (!view.mcc$hasListener(self)) view.addListener(self);
        }
        mcc$tickListeners(menu);
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
    }

    /** The result slot of a crafting window: mods cast it to {@code SlotCrafting} and read the crafting player from it. Taking the result is the modern slot's. */
    static final class ResultView extends legacyconnector.v1_12_2.net.minecraft.inventory.SlotCrafting {
        private final ViewSlot view;

        ResultView(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting grid, ViewSlot view) {
            super(player, grid, view.inventory, view.getSlotIndex(), view.xPos, view.yPos);
            this.view = view;
        }

        @Override
        public ItemStack getStack() {
            return view.getStack();
        }

        @Override
        public void putStack(ItemStack stack) {
            view.putStack(stack);
        }

        @Override
        public void onSlotChanged() {
            view.onSlotChanged();
        }

        @Override
        public int getSlotStackLimit() {
            return view.getSlotStackLimit();
        }

        @Override
        public int getItemStackLimit(ItemStack stack) {
            return view.getItemStackLimit(stack);
        }

        @Override
        public ItemStack decrStackSize(int amount) {
            return view.decrStackSize(amount);
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return view.canTakeStack(player);
        }

        @Override
        public boolean isEnabled() {
            return view.isEnabled();
        }

        @Override
        public ItemStack onTake(EntityPlayer player, ItemStack stack) {
            return view.onTake(player, stack);
        }
    }

    /** The view of a slot that was of a subclass of {@code Slot} in 1.12.2 (armour, fuel, a furnace's output): mods that ask for exactly {@code Slot} leave it out. */
    static final class SpecialSlot extends ViewSlot implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        SpecialSlot(net.minecraft.world.inventory.Slot modern, legacyconnector.v1_12_2.net.minecraft.inventory.IInventory own, int index) {
            super(modern, own, index);
        }
    }

    /** A modern slot as a 1.12.2 slot: its stack (a live view), validity, limits and the background sprite of empty armour slots. */
    public static class ViewSlot extends Slot {
        private final net.minecraft.world.inventory.Slot modern;

        public ViewSlot(net.minecraft.world.inventory.Slot modern) {
            this(modern, MenuParts1122.slotInventory(modern.container), modern.getContainerSlot());
        }

        /** A slot of the inventory {@code own} (the tile entity 1.12.2's container showed) at {@code index}. */
        ViewSlot(net.minecraft.world.inventory.Slot modern, legacyconnector.v1_12_2.net.minecraft.inventory.IInventory own, int index) {
            super(own, index, modern.x, modern.y);
            this.modern = modern;
            var icon = modern.getNoItemIcon();
            if (icon != null) setBackgroundName(icon.getSecond().toString());
        }

        public net.minecraft.world.inventory.Slot mcc$modern() {
            return modern;
        }

        @Override
        public ItemStack getStack() {
            return Stacks1122.view(modern.getItem());
        }

        @Override
        public void putStack(ItemStack stack) {
            modern.set(Stacks1122.toModernLive(stack));
        }

        @Override
        public void onSlotChanged() {
            modern.setChanged();
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return modern.mayPlace(Stacks1122.toModern(stack));
        }

        @Override
        public int getSlotStackLimit() {
            return modern.getMaxStackSize();
        }

        @Override
        public int getItemStackLimit(ItemStack stack) {
            return modern.getMaxStackSize(Stacks1122.toModern(stack));
        }

        @Override
        public ItemStack decrStackSize(int amount) {
            return Stacks1122.fromModern(modern.remove(amount));
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            var p = modern(player);
            return p == null || modern.mayPickup(p);
        }

        @Override
        public boolean isEnabled() {
            return modern.isActive();
        }

        @Override
        public ItemStack onTake(EntityPlayer player, ItemStack stack) {
            var p = modern(player);
            if (p != null) modern.onTake(p, Stacks1122.toModernLive(stack));
            return stack;
        }
    }
}
