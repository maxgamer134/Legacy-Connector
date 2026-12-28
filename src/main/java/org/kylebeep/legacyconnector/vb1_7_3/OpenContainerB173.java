package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.List;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerInventory;
import legacyconnector.vb1_7_3.net.minecraft.inventory.CraftingInventory;
import legacyconnector.vb1_7_3.net.minecraft.inventory.Inventory;
import legacyconnector.vb1_7_3.net.minecraft.item.ItemStack;
import legacyconnector.vb1_7_3.net.minecraft.screen.CraftingScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.screen.DispenserScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.screen.FurnaceScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.screen.GenericContainerScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.screen.ScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.kylebeep.legacyconnector.core.MenuViews;
import org.kylebeep.legacyconnector.mixin.CraftingMenuAccess1122;

/**
 * Beta's {@code player.craftingInventory} (the open container): a mod's own container while its window is open, for a chest, crafting table or furnace the
 * container class Beta had for it, over the slots of the modern menu, and for any other window a container with its slots.
 */
public final class OpenContainerB173 {
    private OpenContainerB173() {}

    private interface View {
        AbstractContainerMenu modern();

        MenuSlots own();
    }

    /** The container of the player's open window, or null for the player's own inventory. */
    static ScreenHandler of(PlayerEntity actor, Player player) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == null || menu == player.inventoryMenu) return null;
        if (menu instanceof LegacyB173Menu mods) {
            if (mods.legacy() != null) return mods.legacy();
            return mods.gui() instanceof HandledScreen gui ? gui.container : null;
        }
        Object view = MenuViews.get(menu, MenuViews.B1_7_3);
        if (view == null) MenuViews.put(menu, MenuViews.B1_7_3, view = create(actor.inventory, menu));
        return (ScreenHandler) view;
    }

    /** Beta handed out the stacks themselves: what a mod changed in them goes into the modern slots. */
    static void flush(ScreenHandler container) {
        if (container instanceof View view) view.own().markDirty();
    }

    static ScreenHandler create(PlayerInventory inventory, AbstractContainerMenu menu) {
        if (menu instanceof ChestMenu m) return new Chest(inventory, m);
        if (menu instanceof CraftingMenu m) return new Workbench(inventory, m);
        if (menu instanceof AbstractFurnaceMenu m) return new Furnace(inventory, m);
        if (menu instanceof DispenserMenu m) return new Dispenser(inventory, m);
        return new Other(inventory, menu);
    }

    /** The slots of a menu that are not the player's, in order. */
    private static List<Slot> chestSlots(AbstractContainerMenu menu) {
        return menu.slots.stream().filter(s -> !(s.container instanceof net.minecraft.world.entity.player.Inventory)).toList();
    }

    private static ItemStack click(ScreenHandler view, int slot, int button, boolean quick, PlayerEntity actor) {
        AbstractContainerMenu menu = ((View) view).modern();
        if (!(actor != null && actor.mcc$modern instanceof Player player) || button < 0 || button > 1 || slot >= menu.slots.size() || slot < 0 && slot != -999) return null;
        flush(view);
        ItemStack before = slot < 0 ? null : StacksB173.toLegacy(menu.getSlot(slot).getItem());
        ContainerInput type = quick ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP;
        if (player.level().isClientSide()) org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.clickOpenMenu(menu.containerId, slot, button, type);
        else menu.clicked(slot, button, type, player);
        actor.inventory.setCursorStack(StacksB173.toLegacy(menu.getCarried()));
        return before;
    }

    private static ItemStack shiftClick(ScreenHandler view, int index) {
        AbstractContainerMenu menu = ((View) view).modern();
        if (index < 0 || index >= menu.slots.size()) return null;
        flush(view);
        for (Slot s : menu.slots) {
            if (s.container instanceof net.minecraft.world.entity.player.Inventory inv) return StacksB173.toLegacy(menu.quickMoveStack(inv.player, index));
        }
        return null;
    }

    /** Modern slots as a Beta inventory. A stack stays the same object while its slot is unchanged; one changed in place is written by {@link #markDirty}. */
    static final class MenuSlots extends CraftingInventory {
        private final List<Slot> slots;
        private final net.minecraft.world.item.ItemStack[] seen;
        private final ItemStack[] given;
        private final String name;

        MenuSlots(List<Slot> slots, int width, int height, String name) {
            super(null, width, height);
            this.slots = slots;
            this.name = name;
            this.seen = new net.minecraft.world.item.ItemStack[slots.size()];
            this.given = new ItemStack[slots.size()];
        }

        @Override public int size() { return slots.size(); }

        @Override
        public ItemStack getStack(int slot) {
            if (slot < 0 || slot >= slots.size()) return null;
            var now = slots.get(slot).getItem();
            if (seen[slot] == null || !net.minecraft.world.item.ItemStack.matches(now, seen[slot])) read(slot, now);
            return stacks[slot];
        }

        private void read(int slot, net.minecraft.world.item.ItemStack now) {
            seen[slot] = now.copy();
            stacks[slot] = StacksB173.toLegacy(now);
            given[slot] = stacks[slot] == null ? null : stacks[slot].copy();
        }

        @Override
        public ItemStack removeStack(int slot, int amount) {
            if (getStack(slot) == null) return null;
            markDirty();
            var taken = slots.get(slot).remove(amount);
            read(slot, slots.get(slot).getItem());
            return StacksB173.toLegacy(taken);
        }

        @Override
        public void setStack(int slot, ItemStack stack) {
            if (slot < 0 || slot >= slots.size()) return;
            Slot modern = slots.get(slot);
            modern.set(stack == null || stack.count <= 0 ? net.minecraft.world.item.ItemStack.EMPTY : StacksB173.toModern(stack));
            seen[slot] = modern.getItem().copy();
            stacks[slot] = stack;
            given[slot] = stack == null ? null : stack.copy();
        }

        @Override
        public void markDirty() {
            for (int i = 0; i < stacks.length && i < seen.length; i++) {
                if (seen[i] == null || ItemStack.areEqual(stacks[i], given[i])) continue;
                var now = slots.get(i).getItem();
                if (!net.minecraft.world.item.ItemStack.matches(now, seen[i])) read(i, now); // the game changed the slot since: that stands
                else if (stacks[i] != null && given[i] != null && stacks[i].count > 0 && stacks[i].itemId == given[i].itemId && stacks[i].getDamage() == given[i].getDamage()) {
                    slots.get(i).set(now.copyWithCount(stacks[i].count)); // only the count: a modern item's components stay
                    seen[i] = slots.get(i).getItem().copy();
                    given[i] = stacks[i].copy();
                } else setStack(i, stacks[i]);
            }
        }

        @Override public String getName() { return name; }
    }

    private static final class Chest extends GenericContainerScreenHandler implements View {
        private final AbstractContainerMenu modern;
        private final MenuSlots own;

        Chest(PlayerInventory inventory, ChestMenu menu) {
            this(inventory, menu, new MenuSlots(chestSlots(menu), 9, menu.getRowCount(), menu.getRowCount() > 3 ? "Large chest" : "Chest"));
        }

        private Chest(PlayerInventory inventory, ChestMenu menu, MenuSlots own) {
            super(inventory, own);
            if (menu.getContainer() instanceof LegacyInventoryB173 mods) this.inventory = mods.legacy(); // displayGUIChest with a mod's inventory
            this.modern = menu;
            this.own = own;
            this.syncId = menu.containerId;
        }

        @Override public AbstractContainerMenu modern() { return modern; }
        @Override public MenuSlots own() { return own; }
        @Override public ItemStack onSlotClick(int slot, int button, boolean quick, PlayerEntity player) { return click(this, slot, button, quick, player); }
        @Override public ItemStack quickMove(int index) { return shiftClick(this, index); }
        @Override public boolean canUse(PlayerEntity player) { return !(player.mcc$modern instanceof Player p) || modern.stillValid(p); }
        /** The modern menu works out results and gives back what lies in it. */
        @Override public void onSlotUpdate(Inventory inventory) {}
        @Override public void onClosed(PlayerEntity player) {}
    }

    private static final class Workbench extends CraftingScreenHandler implements View {
        private final AbstractContainerMenu modern;
        private final MenuSlots own;

        Workbench(PlayerInventory inventory, CraftingMenu menu) {
            this(inventory, menu, new MenuSlots(chestSlots(menu).subList(1, 10), 3, 3, "Crafting"), new MenuSlots(chestSlots(menu).subList(0, 1), 1, 1, "Result"));
        }

        private Workbench(PlayerInventory inventory, CraftingMenu menu, MenuSlots grid, MenuSlots result) {
            super(inventory, grid, result);
            this.modern = menu;
            this.own = grid;
            this.syncId = menu.containerId;
            grid.handler = this;
            Player player = inventory.player.mcc$modern instanceof Player p ? p : null;
            var access = ((Object) menu) instanceof CraftingMenuAccess1122 a ? a.legacyconnector$access() : ContainerLevelAccess.NULL;
            var pos = access.evaluate((level, at) -> at).orElseGet(() -> player == null ? net.minecraft.core.BlockPos.ZERO : player.blockPosition());
            this.world = player == null || player.level() == null ? null : World.mcc$wrap(player.level());
            this.x = pos.getX();
            this.y = pos.getY();
            this.z = pos.getZ();
        }

        @Override public AbstractContainerMenu modern() { return modern; }
        @Override public MenuSlots own() { return own; }
        @Override public ItemStack onSlotClick(int slot, int button, boolean quick, PlayerEntity player) { return click(this, slot, button, quick, player); }
        @Override public ItemStack quickMove(int index) { return shiftClick(this, index); }
        @Override public boolean canUse(PlayerEntity player) { return !(player.mcc$modern instanceof Player p) || modern.stillValid(p); }
        /** The modern menu works out results and gives back what lies in it. */
        @Override public void onSlotUpdate(Inventory inventory) {}
        @Override public void onClosed(PlayerEntity player) {}
    }

    private static final class Furnace extends FurnaceScreenHandler implements View {
        private final AbstractContainerMenu modern;
        private final MenuSlots own;

        Furnace(PlayerInventory inventory, AbstractFurnaceMenu menu) {
            this(inventory, menu, new MenuSlots(chestSlots(menu), 1, 3, "Furnace"));
        }

        private Furnace(PlayerInventory inventory, AbstractFurnaceMenu menu, MenuSlots own) {
            super(inventory, menu.slots.get(0).container instanceof AbstractFurnaceBlockEntity be
                    && BlockEntityViewsB173.wrap(be) instanceof FurnaceBlockEntity tile ? tile : new FurnaceBlockEntity(), own);
            this.modern = menu;
            this.own = own;
            this.syncId = menu.containerId;
        }

        @Override public AbstractContainerMenu modern() { return modern; }
        @Override public MenuSlots own() { return own; }
        @Override public ItemStack onSlotClick(int slot, int button, boolean quick, PlayerEntity player) { return click(this, slot, button, quick, player); }
        @Override public ItemStack quickMove(int index) { return shiftClick(this, index); }
        @Override public boolean canUse(PlayerEntity player) { return !(player.mcc$modern instanceof Player p) || modern.stillValid(p); }
        /** The modern menu works out results and gives back what lies in it. */
        @Override public void onSlotUpdate(Inventory inventory) {}
        @Override public void onClosed(PlayerEntity player) {}
    }

    private static final class Dispenser extends DispenserScreenHandler implements View {
        private final AbstractContainerMenu modern;
        private final MenuSlots own;

        Dispenser(PlayerInventory inventory, DispenserMenu menu) {
            this(inventory, menu, new MenuSlots(chestSlots(menu), 3, 3, "Trap"));
        }

        private Dispenser(PlayerInventory inventory, DispenserMenu menu, MenuSlots own) {
            super(inventory, menu.slots.get(0).container instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity be
                    && BlockEntityViewsB173.wrap(be) instanceof DispenserBlockEntity tile ? tile : new DispenserBlockEntity(), own);
            this.modern = menu;
            this.own = own;
            this.syncId = menu.containerId;
        }

        @Override public AbstractContainerMenu modern() { return modern; }
        @Override public MenuSlots own() { return own; }
        @Override public ItemStack onSlotClick(int slot, int button, boolean quick, PlayerEntity player) { return click(this, slot, button, quick, player); }
        @Override public ItemStack quickMove(int index) { return shiftClick(this, index); }
        @Override public boolean canUse(PlayerEntity player) { return !(player.mcc$modern instanceof Player p) || modern.stillValid(p); }
        /** The modern menu gives back what lies in it. */
        @Override public void onSlotUpdate(Inventory inventory) {}
        @Override public void onClosed(PlayerEntity player) {}
    }

    private static final class Other extends ScreenHandler implements View {
        private final AbstractContainerMenu modern;
        private final MenuSlots own;

        Other(PlayerInventory inventory, AbstractContainerMenu menu) {
            this.modern = menu;
            this.syncId = menu.containerId;
            List<Slot> others = chestSlots(menu);
            this.own = new MenuSlots(others, 1, others.size(), "Container");
            for (Slot s : menu.slots) {
                boolean players = s.container instanceof net.minecraft.world.entity.player.Inventory;
                addSlot(new legacyconnector.vb1_7_3.net.minecraft.screen.slot.Slot(players ? inventory : own, players ? s.getContainerSlot() : others.indexOf(s), s.x, s.y));
            }
        }

        @Override public AbstractContainerMenu modern() { return modern; }
        @Override public MenuSlots own() { return own; }
        @Override public ItemStack onSlotClick(int slot, int button, boolean quick, PlayerEntity player) { return click(this, slot, button, quick, player); }
        @Override public ItemStack quickMove(int index) { return shiftClick(this, index); }
        @Override public boolean canUse(PlayerEntity player) { return !(player.mcc$modern instanceof Player p) || modern.stillValid(p); }
        /** The modern menu works out results and gives back what lies in it. */
        @Override public void onSlotUpdate(Inventory inventory) {}
        @Override public void onClosed(PlayerEntity player) {}
    }
}
