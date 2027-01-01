package org.kylebeep.legacyconnector.v1_7_10.gui;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest;
import legacyconnector.v1_7_10.net.minecraft.inventory.SlotCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.mixin.CompoundContainerAccess1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** What the 1.7.10 views of the game's menus ({@link ModernContainers1710}) are built from and what they share. */
final class MenuParts1710 {
    private MenuParts1710() {}

    /** The player whose inventory the menu shows, or null. */
    static Player modernPlayer(AbstractContainerMenu menu) {
        for (int i = menu.slots.size() - 1; i >= 0; i--) {
            if (menu.slots.get(i).container instanceof Inventory inv) return inv.player;
        }
        return null;
    }

    static EntityPlayer player(AbstractContainerMenu menu) {
        Player p = modernPlayer(menu);
        return p != null && EntityBridge.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
    }

    static boolean onClient(AbstractContainerMenu menu) {
        Player p = modernPlayer(menu);
        return p != null && p.level() != null && p.level().isClientSide;
    }

    private static Player modern(EntityPlayer player) {
        return player != null && player.mcc$entity instanceof Player p ? p : null;
    }

    /** The world of the menu's block (a client's menu does not know its block: its player's). */
    static World world(AbstractContainerMenu menu, ContainerLevelAccess access) {
        return access.evaluate((level, pos) -> World.mcc$wrap(level)).orElseGet(() -> {
            Player p = modernPlayer(menu);
            return p == null || p.level() == null ? null : World.mcc$wrap(p.level());
        });
    }

    /** The position of the menu's block; on the client the player's, which is what 1.7.10's client built its containers with. */
    static BlockPos pos(AbstractContainerMenu menu, ContainerLevelAccess access) {
        return access.evaluate((level, pos) -> pos.immutable()).orElseGet(() -> {
            Player p = modernPlayer(menu);
            return p == null || p.level() == null ? BlockPos.ZERO : p.blockPosition();
        });
    }

    /** The tile entity at the menu's block when it is a {@code type} (server), or null. */
    static <T> T tile(Class<T> type, net.minecraft.world.Container modern) {
        IInventory mods = ofMod(modern);
        if (mods != null) return type.isInstance(mods) ? type.cast(mods) : null;
        if (!(modern instanceof BlockEntity be) || be.getLevel() == null) return null;
        var p = be.getBlockPos();
        TileEntity tile = World.mcc$wrap(be.getLevel()).getTileEntity(p.getX(), p.getY(), p.getZ());
        return type.isInstance(tile) ? type.cast(tile) : null;
    }

    /** The inventory 1.7.10's container of this menu had: the tile entity on the server (both chests of a double one, the player's ender chest). */
    static IInventory inventory(AbstractContainerMenu menu, net.minecraft.world.Container modern) {
        IInventory own = own(modern);
        if (own != null) return own;
        if (((Object) modern) instanceof CompoundContainerAccess1122 two) {
            IInventory a = own(two.legacyconnector$first());
            IInventory b = own(two.legacyconnector$second());
            if (a != null && b != null) return new InventoryLargeChest("container.chestDouble", a, b);
        }
        if (modern instanceof PlayerEnderChestContainer) {
            EntityPlayer p = player(menu);
            if (p != null && p.mcc$player().getEnderChestInventory() == modern) return p.getInventoryEnderChest();
        }
        return new Titled(menu, modern);
    }

    /** A mod's inventory shown in one of the game's windows (displayGUIChest, a mod's furnace), or null. */
    private static IInventory ofMod(net.minecraft.world.Container modern) {
        if (modern instanceof VanillaWindows1710.FourSlots stand) return stand.own().legacy();
        return modern instanceof LegacyInventoryContainer mods ? mods.legacy() : null;
    }

    private static IInventory own(net.minecraft.world.Container modern) {
        IInventory mods = ofMod(modern);
        if (mods != null) return mods;
        return tile(IInventory.class, modern);
    }

    /** The inventory of a slot no container view names: the player's own as {@code player.inventory}, else a view of the modern one. */
    private static IInventory slotInventory(net.minecraft.world.Container modern) {
        if (modern instanceof Inventory inv && inv.player != null && inv.player.getInventory() == inv && EntityBridge.wrap(inv.player) instanceof EntityPlayer p) {
            return p.inventory;
        }
        return ModernInventory1710.of(modern);
    }

    /**
     * Takes out the views from the first slot on that the menu no longer has there: the game's creative window swaps its whole slot list when its inventory tab
     * is shown or left. Slots a mod put into the container itself stay.
     */
    static void dropReplaced(Container view, AbstractContainerMenu menu) {
        for (int i = 0; i < view.inventorySlots.size(); i++) {
            if (!(view.inventorySlots.get(i) instanceof ViewSlot slot) || i < menu.slots.size() && menu.slots.get(i) == slot.mcc$modern()) continue;
            view.inventorySlots.subList(i, view.inventorySlots.size()).clear();
            if (view.inventoryItemStacks.size() > i) view.inventoryItemStacks.subList(i, view.inventoryItemStacks.size()).clear();
            return;
        }
    }

    /** Whether 1.7.10 had a {@code Slot} there and no subclass. The game's menus agree with its containers, save for the anvil's two inputs and a furnace's fuel. */
    private static boolean plain(AbstractContainerMenu menu, Slot slot, int index) {
        return slot.getClass() == Slot.class || slot.getClass() == net.minecraft.world.inventory.FurnaceFuelSlot.class
                || menu instanceof net.minecraft.world.inventory.AnvilMenu && index < 2;
    }

    /** Adds the views of slots the menu has and the container does not; {@code own} is the inventory of the slots that are not the player's. */
    static void addSlots(Container view, AbstractContainerMenu menu, IInventory own) {
        addSlots(view, menu, own, menu.slots.size());
    }

    /** The same for the menu's first {@code end} slots only. */
    static void addSlots(Container view, AbstractContainerMenu menu, IInventory own, int end) {
        IInventory grid = view instanceof ContainerWorkbench w ? w.craftMatrix : view instanceof ContainerPlayer p ? p.craftMatrix : null;
        dropReplaced(view, menu);
        for (int i = view.inventorySlots.size(); i < Math.min(end, menu.slots.size()); i++) {
            Slot slot = menu.slots.get(i);
            if (grid != null && slot instanceof ResultSlot) {
                view.mcc$addSlot(new ResultView(player(menu), grid, new ViewSlot(slot, slotInventory(slot.container), slot.getContainerSlot())));
                continue;
            }
            boolean mine = own != null && !(slot.container instanceof Inventory) && i < own.getSizeInventory();
            IInventory inventory = mine ? own : slotInventory(slot.container);
            int index = mine ? i : slot.getContainerSlot();
            view.mcc$addSlot(plain(menu, slot, i) ? new ViewSlot(slot, inventory, index) : new SpecialSlot(slot, inventory, index));
        }
    }

    static boolean canInteract(AbstractContainerMenu menu, EntityPlayer player) {
        Player p = modern(player);
        return p == null || menu.stillValid(p);
    }

    static ItemStack transfer(AbstractContainerMenu menu, EntityPlayer player, int index) {
        Player p = modern(player);
        return p == null ? null : ItemStack.mcc$wrap(menu.quickMoveStack(p, index));
    }

    static boolean button(AbstractContainerMenu menu, EntityPlayer player, int id) {
        Player p = modern(player);
        return p != null && menu.clickMenuButton(p, id);
    }

    /** A click as the player makes it: on the client through the game mode (the server is told), elsewhere on the menu directly. */
    static ItemStack click(Container view, AbstractContainerMenu menu, int slotId, int button, int mode, EntityPlayer player) {
        ItemStack before = slotId >= 0 && slotId < view.inventorySlots.size()
                ? ((legacyconnector.v1_7_10.net.minecraft.inventory.Slot) view.inventorySlots.get(slotId)).getStack() : null;
        if (before != null) before = before.copy();
        Player p = modern(player);
        ClickType[] types = ClickType.values();
        if (p == null || mode < 0 || mode >= types.length) return before;
        if (p.level().isClientSide) org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.clickOpenMenu(menu.containerId, slotId, button, types[mode]);
        else menu.clicked(slotId, button, types[mode], p);
        return before;
    }

    /** A plain inventory shown by one menu: on the client its name is the window's title, as 1.7.10's client named it. */
    private static final class Titled extends ModernInventory1710 {
        private final AbstractContainerMenu menu;

        Titled(AbstractContainerMenu menu, net.minecraft.world.Container modern) {
            super(modern);
            this.menu = menu;
        }

        private String title() {
            return onClient(menu) ? org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.titleOf(menu) : null;
        }

        @Override
        public String getInventoryName() {
            String title = title();
            return title == null ? super.getInventoryName() : title;
        }

        @Override
        public boolean hasCustomInventoryName() {
            return title() != null || super.hasCustomInventoryName();
        }
    }

    /** The first slots of a menu as one inventory (a horse's saddle, armour and chest lie in two modern ones). */
    static final class Slots extends net.minecraft.world.SimpleContainer {
        private final AbstractContainerMenu menu;
        private final int size;

        Slots(AbstractContainerMenu menu, int size) {
            super(0);
            this.menu = menu;
            this.size = size;
        }

        private List<Slot> slots() {
            return menu.slots.subList(0, size);
        }

        @Override
        public int getContainerSize() {
            return size;
        }

        @Override
        public boolean isEmpty() {
            for (Slot s : slots()) if (s.hasItem()) return false;
            return true;
        }

        @Override
        public net.minecraft.world.item.ItemStack getItem(int slot) {
            return slots().get(slot).getItem();
        }

        @Override
        public net.minecraft.world.item.ItemStack removeItem(int slot, int amount) {
            return slots().get(slot).remove(amount);
        }

        @Override
        public net.minecraft.world.item.ItemStack removeItemNoUpdate(int slot) {
            Slot s = slots().get(slot);
            return s.container.removeItemNoUpdate(s.getContainerSlot());
        }

        @Override
        public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
            slots().get(slot).set(stack);
        }

        @Override
        public void setChanged() {
            for (Slot s : slots()) s.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return menu.stillValid(player);
        }

        @Override
        public boolean canPlaceItem(int slot, net.minecraft.world.item.ItemStack stack) {
            return slots().get(slot).mayPlace(stack);
        }

        @Override
        public void clearContent() {
            for (Slot s : slots()) s.set(net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    /** The result slot of a crafting window: mods cast it to {@code SlotCrafting} and read the crafting player from it. Taking the result is the modern slot's. */
    static final class ResultView extends SlotCrafting {
        private final ViewSlot view;

        ResultView(EntityPlayer player, IInventory grid, ViewSlot view) {
            super(player, grid, view.inventory, view.getSlotIndex(), view.xDisplayPosition, view.yDisplayPosition);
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
        public ItemStack decrStackSize(int amount) {
            return view.decrStackSize(amount);
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return view.canTakeStack(player);
        }

        @Override
        public boolean canBeHovered() {
            return view.canBeHovered();
        }

        @Override
        public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
            view.onPickupFromSlot(player, stack);
        }
    }

    /** The view of a slot that was of a subclass of {@code Slot} in 1.7.10 (armour, a furnace's output): mods that ask for exactly {@code Slot} leave it out. */
    static final class SpecialSlot extends ViewSlot implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        SpecialSlot(Slot modern, IInventory inventory, int index) {
            super(modern, inventory, index);
        }
    }

    /** A modern slot as a 1.7.10 slot: its stack, validity and limits. */
    static class ViewSlot extends legacyconnector.v1_7_10.net.minecraft.inventory.Slot {
        private final Slot modern;

        ViewSlot(Slot modern, IInventory inventory, int index) {
            super(inventory, index, modern.x, modern.y);
            this.modern = modern;
        }

        Slot mcc$modern() {
            return modern;
        }

        @Override
        public ItemStack getStack() {
            return ItemStack.mcc$wrap(modern.getItem());
        }

        @Override
        public void putStack(ItemStack stack) {
            modern.set(ItemStack.mcc$toModern(stack));
        }

        @Override
        public void onSlotChanged() {
            modern.setChanged();
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return modern.mayPlace(ItemStack.mcc$toModern(stack));
        }

        @Override
        public int getSlotStackLimit() {
            return Math.min(64, modern.getMaxStackSize());
        }

        @Override
        public ItemStack decrStackSize(int amount) {
            return ItemStack.mcc$wrap(modern.remove(amount));
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            Player p = MenuParts1710.modern(player);
            return p == null || modern.mayPickup(p);
        }

        @Override
        public boolean canBeHovered() {
            return modern.isActive();
        }

        @Override
        public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
            Player p = MenuParts1710.modern(player);
            if (p != null) modern.onTake(p, ItemStack.mcc$toModern(stack));
        }
    }
}
