package org.kylebeep.legacyconnector.v1_7_10.gui;

import legacyconnector.v1_7_10.net.minecraft.entity.IMerchant;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerChest;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerDispenser;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerFurnace;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerHopper;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerHorseInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerMerchant;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryMerchant;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import org.kylebeep.legacyconnector.core.MenuViews;
import org.kylebeep.legacyconnector.core.OldTradingWindow;
import org.kylebeep.legacyconnector.mixin.BeaconMenuAccess1122;
import org.kylebeep.legacyconnector.mixin.CraftingMenuAccess1122;
import org.kylebeep.legacyconnector.mixin.EnchantmentMenuAccess1122;
import org.kylebeep.legacyconnector.mixin.HorseInventoryMenuAccess1122;
import org.kylebeep.legacyconnector.mixin.ItemCombinerMenuAccess1122;
import org.kylebeep.legacyconnector.mixin.MerchantMenuAccess1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MerchantBridge;

/**
 * The containers 1.7.10 code finds in {@code player.openContainer} while one of the game's windows is open, and in {@code player.inventoryContainer}: the
 * container class 1.7.10 had for the window ({@code openContainer instanceof ContainerChest}), with the window id, the slots (the modern menu's, in its
 * order: the enchanting table has the lapis as slot 1, the brewing stand the fuel as slot 4) and the listeners. Clicks,
 * shift-clicks and results are the modern menu's. A window 1.7.10 did not have is a plain {@link Container}.
 */
public final class ModernContainers1710 {
    private ModernContainers1710() {}

    /** The container of a menu (one per menu; a hosted legacy container is itself). */
    public static Container of(AbstractContainerMenu menu) {
        if (menu == null) return null;
        if (menu instanceof LegacyMenu hosted) return hosted.legacy();
        ModernMenuView1710 view = (ModernMenuView1710) MenuViews.get(menu, MenuViews.V1_7_10);
        if (view == null) {
            MenuViews.put(menu, MenuViews.V1_7_10, view = create(menu));
            if (view instanceof Workbench bench) bench.created();
        }
        view.mcc$sync();
        return (Container) view;
    }

    /** The tile entity of a furnace, brewing stand or dispenser view (the client's own one there), or null. */
    public static legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tileOf(Container view) {
        if (view instanceof Furnace f) return f.shownTile();
        if (view instanceof Brewing b) return b.shownTile();
        return view instanceof Dispenser d ? d.shownTile() : null;
    }

    /** The animal of a horse window's view, or null. */
    public static EntityHorse horseOf(Container view) {
        return view instanceof Horse h ? h.animal : null;
    }

    /** The per-tick call of a server player's open menu: 1.7.10's {@code openContainer.detectAndSendChanges()}, when a mod listens on its view. */
    public static void tick(AbstractContainerMenu menu) {
        if (menu != null && MenuViews.get(menu, MenuViews.V1_7_10) instanceof ModernMenuView1710 view) view.mcc$tickCrafters();
    }

    private static ModernMenuView1710 create(AbstractContainerMenu menu) {
        if (menu instanceof InventoryMenu m) return new Inventory(m);
        if (menu instanceof ChestMenu m) return new Chest(m);
        if (menu instanceof CraftingMenu m) return new Workbench(m);
        if (menu instanceof MerchantMenu m) return new Trading(m);
        if (menu instanceof AbstractFurnaceMenu m) return new Furnace(m);
        if (menu instanceof AnvilMenu m) return new Repair(m);
        if (menu instanceof EnchantmentMenu m) return new Enchantment(m);
        if (menu instanceof BrewingStandMenu m) return new Brewing(m);
        if (menu instanceof BeaconMenu m) return new Beacon(m);
        if (menu instanceof HopperMenu m) return new Hopper(m);
        if (menu instanceof DispenserMenu m) return new Dispenser(m);
        // by name: the class is the client's, and no server menu is asked to load it
        if (menu.getClass().getName().endsWith("CreativeModeInventoryScreen$ItemPickerMenu")) return new CreativeContainer1710(menu);
        if (menu instanceof HorseInventoryMenu m && ((Object) m) instanceof HorseInventoryMenuAccess1122 a
                && EntityBridge.wrap(a.legacyconnector$horse()) instanceof EntityHorse horse) return new Horse(m, horse);
        return new Plain(menu);
    }

    private static MerchantRecipe recipe(net.minecraft.world.item.trading.MerchantOffer offer) {
        var second = offer.getCostB();
        MerchantRecipe recipe = new MerchantRecipe(ItemStack.mcc$wrap(offer.getCostA()), second.isEmpty() ? null : ItemStack.mcc$wrap(second), ItemStack.mcc$wrap(offer.getResult()));
        recipe.mcc$setUses(offer.getUses(), offer.getMaxUses());
        return recipe;
    }

    /** A window 1.7.10 did not have. */
    static final class Plain extends Container implements ModernMenuView1710 {
        private final AbstractContainerMenu modern;

        Plain(AbstractContainerMenu modern) {
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, null);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }

        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            return MenuParts1710.button(modern, player, id);
        }
    }

    /** The player's own inventory ({@code player.inventoryContainer}). */
    static final class Inventory extends ContainerPlayer implements ModernMenuView1710 {
        private final InventoryMenu modern;

        Inventory(InventoryMenu modern) {
            super(MenuParts1710.player(modern), !MenuParts1710.onClient(modern));
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.craftMatrix = new InventoryCrafting((CraftingContainer) modern.slots.get(modern.getResultSlotIndex() + 1).container, this);
            this.craftResult = ModernInventory1710.of(modern.slots.get(modern.getResultSlotIndex()).container);
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        /** 1.7.10's container ended with the hotbar (45 slots, no offhand): sorting mods take its last 36 slots for the player's. */
        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, null, InventoryMenu.SHIELD_SLOT);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }
    }

    /** A chest, barrel or ender chest. */
    static final class Chest extends ContainerChest implements ModernMenuView1710 {
        private final ChestMenu modern;

        Chest(ChestMenu modern) {
            super(MenuParts1710.inventory(modern, modern.getContainer()));
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, getLowerChestInventory());
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A crafting table. */
    static final class Workbench extends ContainerWorkbench implements ModernMenuView1710 {
        private final CraftingMenu modern;
        private final World world;
        private final BlockPos pos;

        /** Coremod place WORKBENCH_INIT, the constructor's tail in 1.7.10; run once the menu knows its view (a hook may ask for the open container). */
        void created() {
            EntityPlayer player = MenuParts1710.player(modern);
            if (player != null) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer.workbenchCreated(this, player.inventory, world, pos.getX(), pos.getY(), pos.getZ());
            }
        }

        Workbench(CraftingMenu modern) {
            this(modern, ((Object) modern) instanceof CraftingMenuAccess1122 a ? a.legacyconnector$access() : ContainerLevelAccess.NULL);
        }

        private Workbench(CraftingMenu modern, ContainerLevelAccess access) {
            this(modern, MenuParts1710.world(modern, access), MenuParts1710.pos(modern, access));
        }

        private Workbench(CraftingMenu modern, World world, BlockPos pos) {
            super(world, pos.getX(), pos.getY(), pos.getZ());
            this.world = world;
            this.pos = pos;
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.craftMatrix = new InventoryCrafting((CraftingContainer) modern.slots.get(modern.getResultSlotIndex() + 1).container, this);
            this.craftResult = ModernInventory1710.of(modern.slots.get(modern.getResultSlotIndex()).container);
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, null);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }
    }

    /** A furnace, smoker or blast furnace. */
    static final class Furnace extends ContainerFurnace implements ModernMenuView1710 {
        private final AbstractFurnaceMenu modern;
        private final IInventory own;
        /** The client's own tile entity, which shows the values the server sends; null on the server. */
        private final TileEntityFurnace client;

        Furnace(AbstractFurnaceMenu modern) {
            this(modern, MenuParts1710.tile(TileEntityFurnace.class, modern.slots.get(0).container));
        }

        private Furnace(AbstractFurnaceMenu modern, TileEntityFurnace tile) {
            super(tile != null ? tile : new TileEntityFurnace());
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = tile != null ? tile : MenuParts1710.inventory(modern, modern.slots.get(0).container);
            this.client = tile == null ? (TileEntityFurnace) mcc$tile() : null;
            mcc$sync();
        }

        TileEntityFurnace shownTile() {
            return mcc$tile();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
            if (client == null) return;
            client.furnaceBurnTime = modern.data.get(0);
            client.currentItemBurnTime = modern.data.get(1);
            client.furnaceCookTime = modern.data.get(2);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A brewing stand. */
    static final class Brewing extends ContainerBrewingStand implements ModernMenuView1710 {
        private final BrewingStandMenu modern;
        private final IInventory own;
        /** The client's own tile entity, which shows the values the server sends; null on the server. */
        private final TileEntityBrewingStand client;

        Brewing(BrewingStandMenu modern) {
            this(modern, MenuParts1710.tile(TileEntityBrewingStand.class, modern.slots.get(0).container));
        }

        private Brewing(BrewingStandMenu modern, TileEntityBrewingStand tile) {
            super(tile != null ? tile : new TileEntityBrewingStand());
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = tile != null ? tile : MenuParts1710.inventory(modern, modern.slots.get(0).container);
            this.client = tile == null ? (TileEntityBrewingStand) mcc$tile() : null;
            mcc$sync();
        }

        TileEntityBrewingStand shownTile() {
            return mcc$tile();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
            if (client != null) client.setBrewTime(modern.getBrewingTicks());
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A dispenser or dropper. */
    static final class Dispenser extends ContainerDispenser implements ModernMenuView1710 {
        private final DispenserMenu modern;
        private final IInventory own;

        Dispenser(DispenserMenu modern) {
            this(modern, MenuParts1710.tile(TileEntityDispenser.class, modern.slots.get(0).container));
        }

        private Dispenser(DispenserMenu modern, TileEntityDispenser tile) {
            super(tile != null ? tile : new TileEntityDispenser());
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = tile != null ? tile : MenuParts1710.inventory(modern, modern.slots.get(0).container);
            mcc$sync();
        }

        TileEntityDispenser shownTile() {
            return mcc$tile();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A hopper. */
    static final class Hopper extends ContainerHopper implements ModernMenuView1710 {
        private final HopperMenu modern;
        private final IInventory own;

        Hopper(HopperMenu modern) {
            this(modern, MenuParts1710.inventory(modern, modern.slots.get(0).container));
        }

        private Hopper(HopperMenu modern, IInventory own) {
            super(own);
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = own;
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A beacon: {@code func_148327_e()} is its tile entity (a client's: one of its own with the level). */
    static final class Beacon extends ContainerBeacon implements ModernMenuView1710 {
        private final BeaconMenu modern;

        Beacon(BeaconMenu modern) {
            super(beacon(modern));
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            mcc$sync();
        }

        private static TileEntityBeacon beacon(BeaconMenu modern) {
            var access = ((Object) modern) instanceof BeaconMenuAccess1122 a ? a.legacyconnector$access() : ContainerLevelAccess.NULL;
            return access.evaluate((level, pos) -> World.mcc$wrap(level).getTileEntity(pos.getX(), pos.getY(), pos.getZ()) instanceof TileEntityBeacon tile ? tile : null)
                    .orElseGet(TileEntityBeacon::new);
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, null);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** A horse, donkey or mule. */
    static final class Horse extends ContainerHorseInventory implements ModernMenuView1710 {
        private final HorseInventoryMenu modern;
        private final IInventory own;
        private final EntityHorse animal;

        Horse(HorseInventoryMenu modern, EntityHorse horse) {
            this(modern, horse, ModernInventory1710.of(new MenuParts1710.Slots(modern, modern.slots.size() - 36)));
        }

        private Horse(HorseInventoryMenu modern, EntityHorse horse, IInventory own) {
            super(own, horse, true);
            this.animal = horse;
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = own;
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }
    }

    /** An anvil: cost, inputs and name are the modern one's. */
    static final class Repair extends ContainerRepair implements ModernMenuView1710 {
        private final AnvilMenu modern;
        private final IInventory own;

        Repair(AnvilMenu modern) {
            this(modern, ((Object) modern) instanceof ItemCombinerMenuAccess1122 a ? a.legacyconnector$access() : ContainerLevelAccess.NULL);
        }

        private Repair(AnvilMenu modern, ContainerLevelAccess access) {
            this(modern, MenuParts1710.world(modern, access), MenuParts1710.pos(modern, access), ModernInventory1710.of(modern.slots.get(0).container));
        }

        private Repair(AnvilMenu modern, World world, BlockPos pos, IInventory own) {
            super(own, ModernInventory1710.of(modern.slots.get(modern.getResultSlot()).container), world, pos.getX(), pos.getY(), pos.getZ(), MenuParts1710.player(modern));
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.own = own;
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, own);
            maximumCost = modern.getCost();
            mcc$setMaterialCost(modern.repairItemCountCost);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }

        @Override
        public void updateRepairOutput() {
            modern.createResult();
            mcc$sync();
        }

        @Override
        public void updateItemName(String name) {
            modern.setItemName(name == null ? "" : name);
            mcc$sync();
        }
    }

    /** An enchanting table: the three level costs are the modern one's. */
    static final class Enchantment extends ContainerEnchantment implements ModernMenuView1710 {
        private final EnchantmentMenu modern;

        Enchantment(EnchantmentMenu modern) {
            this(modern, ((Object) modern) instanceof EnchantmentMenuAccess1122 a ? a.legacyconnector$access() : ContainerLevelAccess.NULL);
        }

        private Enchantment(EnchantmentMenu modern, ContainerLevelAccess access) {
            this(modern, MenuParts1710.world(modern, access), MenuParts1710.pos(modern, access));
        }

        private Enchantment(EnchantmentMenu modern, World world, BlockPos pos) {
            super(ModernInventory1710.of(modern.slots.get(0).container), world, pos.getX(), pos.getY(), pos.getZ());
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            this.enchantLevels = modern.costs; // the menu's own array: what a mod writes is what the table asks for
            mcc$sync();
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, tableInventory);
            nameSeed = modern.getEnchantmentSeed();
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }

        @Override
        public boolean enchantItem(EntityPlayer player, int id) {
            return MenuParts1710.button(modern, player, id);
        }
    }

    /** A villager's trades (or a mod's own trader). */
    static final class Trading extends ContainerMerchant implements ModernMenuView1710 {
        private final MerchantMenu modern;

        Trading(MerchantMenu modern) {
            this(modern, merchant(modern));
        }

        private Trading(MerchantMenu modern, IMerchant merchant) {
            super(merchant, new Payment(modern, merchant), MenuParts1710.world(modern, ContainerLevelAccess.NULL));
            this.modern = modern;
            this.windowId = modern.containerId;
            this.mcc$menu = modern;
            mcc$sync();
        }

        private static IMerchant merchant(MerchantMenu menu) {
            Merchant trader = ((Object) menu) instanceof MerchantMenuAccess1122 a ? a.legacyconnector$trader() : null;
            IMerchant own = MerchantBridge.legacy(trader);
            if (own != null) return own;
            if (trader instanceof net.minecraft.world.entity.Entity e && EntityBridge.wrap(e) instanceof IMerchant m) return m;
            return new Remote(menu, trader);
        }

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            MenuParts1710.addSlots(this, modern, null);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return MenuParts1710.canInteract(modern, player);
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return MenuParts1710.transfer(modern, player, index);
        }

        @Override
        public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
            return MenuParts1710.click(this, modern, slotId, button, mode, player);
        }

        @Override
        public void detectAndSendChanges() {
            modern.broadcastChanges();
            if (crafters.isEmpty()) return;
            mcc$sync();
            mcc$notifyCrafters();
        }

        @Override
        public void mcc$tickCrafters() {
            if (!crafters.isEmpty()) detectAndSendChanges();
        }

        /** The modern menu gives back what lies in it. */
        @Override
        public void onContainerClosed(EntityPlayer player) {
        }

        /** The modern menu works out the result. */
        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
        }

        @Override
        public void setCurrentRecipeIndex(int index) {
            getMerchantInventory().setCurrentRecipeIndex(index);
        }

        @Override
        public void mcc$oldScreen(boolean open) {
            for (int i = 0; i < Math.min(OldTradingWindow.SLOTS, inventorySlots.size()); i++) {
                if (!(inventorySlots.get(i) instanceof MenuParts1710.ViewSlot slot)) continue;
                slot.xDisplayPosition = open ? OldTradingWindow.x(i) : slot.mcc$modern().x;
                slot.yDisplayPosition = open ? OldTradingWindow.y(i) : slot.mcc$modern().y;
            }
        }
    }

    /** The payment slots and the result of an open trading window. */
    private static final class Payment extends InventoryMerchant {
        private final MerchantMenu menu;
        private final IInventory view;
        private int selected;

        Payment(MerchantMenu menu, IMerchant merchant) {
            super(null, merchant);
            this.menu = menu;
            this.view = ModernInventory1710.of(menu.slots.get(0).container);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return view.getStackInSlot(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return view.decrStackSize(slot, amount);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return view.getStackInSlotOnClosing(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            view.setInventorySlotContents(slot, stack);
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
            if (a.isEmpty() || menu.slots.get(2).getItem().isEmpty()) return null;
            var offer = menu.getOffers().getRecipeFor(a, menu.slots.get(1).getItem(), selected);
            return offer == null ? null : recipe(offer);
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
            return p != null && EntityBridge.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
        }

        @Override
        public MerchantRecipeList getRecipes(EntityPlayer player) {
            MerchantRecipeList list = new MerchantRecipeList();
            for (var offer : menu.getOffers()) list.add(recipe(offer));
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
    }
}
