package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryLargeChest;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.ILockableContainer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.mixin.CompoundContainerAccess1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What the views of the game's menus are built from: whose menu it is, where its block stands, and the inventory 1.12.2 gave its container. */
final class MenuParts1122 {
    private MenuParts1122() {}

    /** The player whose inventory the menu shows, or null. */
    static Player modernPlayer(AbstractContainerMenu menu) {
        for (int i = menu.slots.size() - 1; i >= 0; i--) {
            if (menu.slots.get(i).container instanceof Inventory inv) return inv.player;
        }
        return null;
    }

    static EntityPlayer player(AbstractContainerMenu menu) {
        Player p = modernPlayer(menu);
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
    }

    /** The world of the menu's block; a client's menu does not know its block and answers its player's world, as 1.12.2's did. */
    static World world(AbstractContainerMenu menu, ContainerLevelAccess access) {
        return access.evaluate((level, pos) -> (World) WorldBridge1122.wrap(level)).orElseGet(() -> {
            Player p = modernPlayer(menu);
            return p == null ? null : WorldBridge1122.wrap(p.level());
        });
    }

    /** The position of the menu's block ({@code BlockPos.ORIGIN} on the client, as in 1.12.2). */
    static BlockPos pos(ContainerLevelAccess access) {
        return access.evaluate((level, pos) -> new BlockPos(pos.getX(), pos.getY(), pos.getZ())).orElse(BlockPos.ORIGIN);
    }

    /**
     * The inventory 1.12.2's container of this menu had: the tile entity on the server (both chests of a double one, the player's ender chest), on the
     * client a plain inventory named as the window, with the values the server sends ({@code getField}).
     */
    static IInventory inventory(AbstractContainerMenu menu, net.minecraft.world.Container modern, ContainerData data) {
        IInventory tile = tile(modern);
        if (tile != null) return tile;
        if (((Object) modern) instanceof CompoundContainerAccess1122 two && tile(two.legacyconnector$first()) instanceof ILockableContainer a
                && tile(two.legacyconnector$second()) instanceof ILockableContainer b) {
            return new InventoryLargeChest("container.chestDouble", a, b);
        }
        if (modern instanceof PlayerEnderChestContainer) {
            EntityPlayer p = player(menu);
            if (p != null && p.mcc$player().getEnderChestInventory() == modern) return p.getInventoryEnderChest();
        }
        return new MenuInventory(menu, modern, data);
    }

    private static IInventory tile(net.minecraft.world.Container modern) {
        if (modern instanceof LegacyInventory1122 mods) return mods.legacy(); // a mod's inventory shown in one of the game's windows (displayGUIChest)
        return modern instanceof BlockEntity be && be.getLevel() != null
                && TileViews1122.view(WorldBridge1122.wrap(be.getLevel()), be) instanceof IInventory tile ? tile : null;
    }

    /** The inventory of a slot no container view names: the player's own as {@code player.inventory}, else a view of the modern one. */
    static IInventory slotInventory(net.minecraft.world.Container modern) {
        if (modern instanceof Inventory inv && inv.player != null && inv.player.getInventory() == inv && EntityBridge1122.wrap(inv.player) instanceof EntityPlayer p) {
            return EntityPlayer.mcc$get$inventory(p);
        }
        return ModernInventory1122.of(modern);
    }

    /**
     * Takes out the views from the first slot on that the menu no longer has there: the game's creative window swaps its whole slot list when its inventory tab
     * is shown or left. Slots a mod put into the container itself stay.
     */
    static void dropReplaced(Container view, AbstractContainerMenu menu) {
        for (int i = 0; i < view.inventorySlots.size(); i++) {
            if (!(view.inventorySlots.get(i) instanceof ModernContainer1122.ViewSlot slot) || i < menu.slots.size() && menu.slots.get(i) == slot.mcc$modern()) continue;
            view.inventorySlots.subList(i, view.inventorySlots.size()).clear();
            if (view.inventoryItemStacks.size() > i) view.inventoryItemStacks.subList(i, view.inventoryItemStacks.size()).clear();
            return;
        }
    }

    /** Whether 1.12.2 had a {@code Slot} there and no subclass. The game's menus agree with its containers, save for the anvil's two inputs. */
    private static boolean plain(AbstractContainerMenu menu, Slot slot, int index) {
        return slot.getClass() == Slot.class || menu instanceof net.minecraft.world.inventory.AnvilMenu && index < 2;
    }

    /** Adds the views of slots the menu has and the container does not; {@code own} is the inventory of the slots that are not the player's. */
    static void addSlots(Container view, AbstractContainerMenu menu, IInventory own) {
        InventoryCrafting grid = view instanceof ContainerWorkbench w ? w.craftMatrix : view instanceof ContainerPlayer p ? p.craftMatrix : null;
        dropReplaced(view, menu);
        for (int i = view.inventorySlots.size(); i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (grid != null && slot instanceof ResultSlot) {
                view.mcc$addSlot(new ModernContainer1122.ResultView(player(menu), grid, new ModernContainer1122.ViewSlot(slot)));
                continue;
            }
            boolean mine = own != null && !(slot.container instanceof Inventory) && i < own.getSizeInventory();
            IInventory inventory = mine ? own : slotInventory(slot.container);
            int index = mine ? i : slot.getContainerSlot();
            view.mcc$addSlot(plain(menu, slot, i) ? new ModernContainer1122.ViewSlot(slot, inventory, index) : new ModernContainer1122.SpecialSlot(slot, inventory, index));
        }
    }

    /** The 1.12.2 id of an enchantment the menu names by its place in the game's registry (-1 for none). */
    static int enchantment(AbstractContainerMenu menu, int id) {
        Player p = id < 0 ? null : modernPlayer(menu);
        if (p == null) return -1;
        var holder = p.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).asHolderIdMap().byId(id);
        var key = holder == null ? null : holder.unwrapKey().orElse(null);
        Enchantment legacy = key == null ? null : Enchantment.getEnchantmentByLocation(key.location().toString());
        return legacy == null ? -1 : Enchantment.getEnchantmentID(legacy);
    }

    /** The 1.12.2 id of an effect (0 for none). */
    static int potion(Holder<MobEffect> effect) {
        var key = effect == null ? null : BuiltInRegistries.MOB_EFFECT.getKey(effect.value());
        Potion legacy = key == null ? null : Potion.getPotionFromResourceLocation(key.toString());
        return legacy == null ? 0 : Potion.getIdFromPotion(legacy);
    }

    /** An inventory shown by one menu: its values are the menu's, and on the client its name is the window's title. */
    static class MenuInventory extends ModernInventory1122 {
        private final AbstractContainerMenu menu;
        private final ContainerData data;

        MenuInventory(AbstractContainerMenu menu, net.minecraft.world.Container modern, ContainerData data) {
            super(modern);
            this.menu = menu;
            this.data = data;
        }

        @Override
        public int getField(int id) {
            return data != null && id >= 0 && id < data.getCount() ? data.get(id) : 0;
        }

        @Override
        public void setField(int id, int value) {
            if (data != null && id >= 0 && id < data.getCount()) data.set(id, value);
        }

        @Override
        public int getFieldCount() {
            return data == null ? 0 : data.getCount();
        }

        private String title() {
            Player p = modernPlayer(menu);
            return p != null && p.level() != null && p.level().isClientSide ? org.kylebeep.legacyconnector.v1_12_2.client.ClientMenu1122.title(menu) : null;
        }

        @Override
        public String getName() {
            String title = title();
            return title == null ? super.getName() : title;
        }

        @Override
        public boolean hasCustomName() {
            return title() != null || super.hasCustomName();
        }
    }

    /** The first slots of a menu as one inventory (a horse's saddle, armour and chest lie in two modern ones). */
    static final class Slots implements net.minecraft.world.Container {
        private final AbstractContainerMenu menu;
        private final int size;

        Slots(AbstractContainerMenu menu, int size) {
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
        public ItemStack getItem(int slot) {
            return slots().get(slot).getItem();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return slots().get(slot).remove(amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            Slot s = slots().get(slot);
            return s.container.removeItemNoUpdate(s.getContainerSlot());
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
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
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return slots().get(slot).mayPlace(stack);
        }

        @Override
        public void clearContent() {
            for (Slot s : slots()) s.set(ItemStack.EMPTY);
        }
    }
}
