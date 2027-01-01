package org.kylebeep.legacyconnector.v1_7_10.gui;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ICrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.core.inventory.FollowedSlots;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge;

/**
 * Modern menu hosting a 1.7.10 {@link Container}. Slot syncing is done by modern code through {@link LegacySlot}s; clicks, validity, closing and progress
 * bars call the legacy container.
 */
public class LegacyMenu extends AbstractContainerMenu {
    private final Container legacy;
    /** Client only: the legacy GuiContainer this menu was created for. */
    private final Object clientGui;
    private final Player player;
    private boolean crafterAdded;
    private boolean inSlotClick;
    /** Whether the legacy container class overrides retrySlotClick: shift-clicks then run 1.7.10's algorithm, which calls it (see {@link #legacyQuickMove}). */
    private final boolean overridesRetrySlotClick;
    /** The container comes from a Minecraft 1.4.7 (or 1.2.5) mod: its slotClick knows only the click modes 0 to 3. */
    private final boolean preDragEra;

    public LegacyMenu(MenuType<?> type, int windowId, Inventory playerInventory, Container legacy, Object clientGui) {
        super(type, windowId);
        this.legacy = legacy;
        this.clientGui = clientGui;
        this.player = playerInventory.player;
        this.overridesRetrySlotClick = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(legacy, "retrySlotClick", int.class, int.class, boolean.class, EntityPlayer.class);
        this.preDragEra = isPreDragEraClass(legacy.getClass());
        if (!(legacy instanceof ModernMenuView1710)) { // a mod's screen over the player's own inventory: that container stays the inventory's
            legacy.windowId = windowId;
            legacy.mcc$menu = this;
        }
        this.followed = new FollowedSlots(this, () -> legacy.inventorySlots.size(), i -> addSlot(new LegacySlot(legacy, i, (legacyconnector.v1_7_10.net.minecraft.inventory.Slot) legacy.inventorySlots.get(i))), this::sent);
        mcc$followSlots();
    }

    /** The container's slots as they are now: it may be given some, or lose some, while it is open. */
    private final FollowedSlots followed;

    /** Takes up the slots the container was given or lost since the last look. */
    public final void mcc$followSlots() {
        followed.follow();
    }

    @Override
    public boolean isValidSlotIndex(int slot) {
        mcc$followSlots(); // asked before a click that the client sent is carried out
        return super.isValidSlotIndex(slot);
    }

    /** Over the player's own inventory the clicks are that menu's, and so is the stack on the cursor. */
    @Override
    public net.minecraft.world.item.ItemStack getCarried() {
        return legacy instanceof ModernMenuView1710 view ? view.mcc$modern().getCarried() : super.getCarried();
    }

    @Override
    public void setCarried(net.minecraft.world.item.ItemStack stack) {
        if (legacy instanceof ModernMenuView1710 view) view.mcc$modern().setCarried(stack);
        else super.setCarried(stack);
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        followed.clickStarts();
        try {
            if (!followed.gone(slotId)) click(slotId, button, type, player);
        } finally {
            followed.clickEnds();
        }
    }

    private void click(int slotId, int button, ClickType type, Player player) {
        boolean outermost = !inClick;
        inClick = true;
        try {
            if (outermost && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.SLOT_CLICK.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.slotClickCanceled(legacy, slotId, button, legacyMode(type), player)) return;
            runClick(slotId, button, type, player);
        } finally {
            if (outermost) {
                inClick = false;
                dropEmptiedStacks(player);
            }
        }
    }

    private boolean inClick;

    /** 1.7.10's click mode of a modern click type. */
    public static int mcc$mode(ClickType type) {
        return legacyMode(type);
    }

    /** Whether a click runs in it now. */
    public boolean mcc$clicking() {
        return inClick;
    }

    private static int legacyMode(ClickType type) {
        return switch (type) {
            case PICKUP -> 0;
            case QUICK_MOVE -> 1;
            case SWAP -> 2;
            case CLONE -> 3;
            case THROW -> 4;
            case QUICK_CRAFT -> 5;
            case PICKUP_ALL -> 6;
        };
    }

    /**
     * A stack a click used up stays behind as a stack of size 0. Modern screens draw it as nothing and the server, which sees it as empty
     * too, never resends the slot; but a mod GUI that draws slots and the mouse stack itself gets the legacy view of it and draws its icon
     * without a count (a ghost item). The player's own slots and the mouse stack are emptied properly once the click is over.
     */
    private void dropEmptiedStacks(Player player) {
        if (isEmptied(getCarried())) setCarried(net.minecraft.world.item.ItemStack.EMPTY);
        var items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) {
            if (isEmptied(items.get(i))) items.set(i, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    private static boolean isEmptied(net.minecraft.world.item.ItemStack stack) {
        return stack != net.minecraft.world.item.ItemStack.EMPTY && stack.isEmpty();
    }

    /** The button of a modern swap with the offhand (the swap-hands key over a slot). */
    static final int OFFHAND_SWAP_BUTTON = 40;

    private void runClick(int slotId, int button, ClickType type, Player player) {
        // 1.7.10 had no offhand: its containers guard only the moves it knew (a held bag's screen refuses clicks on the bag), and the swap-hands
        // key would move such an item out from under the open screen
        if (type == ClickType.SWAP && button == OFFHAND_SWAP_BUTTON) return;
        if (slotId >= 0 && slotId < slots.size() && getSlot(slotId) instanceof LegacySlot slot
                && slot.isAm2SpellBook() && swapAm2SpellBook(slot, button, type, player)) return;
        if (legacy instanceof ModernMenuView1710 || inSlotClick || mustRunModern(preDragEra, type)) {
            if (type == ClickType.QUICK_MOVE && legacyQuickMove(slotId, button, player)) return;
            if (slotId < slots.size()) super.clicked(slotId, button, type, player); // a slot that went away under the pointer
            return;
        }
        inSlotClick = true;
        try {
            legacy.slotClick(slotId, button, type.ordinal(), legacyPlayer(player));
        } finally {
            inSlotClick = false;
        }
    }

    /** The legacy version of the mod whose module (translated jar) holds the class (all mods share one class loader), else the shim package's. */
    private static org.kylebeep.legacyconnector.api.LegacyVersion versionOf(Class<?> cls) {
        ClassLoader loader = cls.getClassLoader();
        for (var r : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (r.mainClass == null || r.mainClass.getModule() != cls.getModule() || r.mainClass.getClassLoader() != loader) continue;
            String v = r.metadata != null && r.metadata.has("sourceVersion") ? r.metadata.get("sourceVersion").getAsString() : r.version;
            if ("1.3.2".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_3_2;
            if ("1.2.5".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_2_5;
            if ("1.1".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_1;
            if ("1.0".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_0;
            if ("1.7.2".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_7_2;
            if ("1.4.7".equals(v)) return org.kylebeep.legacyconnector.api.LegacyVersion.V1_4_7;
            return null;
        }
        return org.kylebeep.legacyconnector.api.internal.VersionLookup.of(cls).orElse(null);
    }

    private static final ClassValue<Boolean> PRE_1_5 = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return isPreDragEra(versionOf(type));
        }
    };

    /** Whether the class is one of a Minecraft 1.4.7 (or 1.2.5) mod. */
    public static boolean isPreDragEraClass(Class<?> cls) {
        return PRE_1_5.get(cls);
    }

    /** 1.2.5 and older {@code GuiContainer.drawScreen} called {@code super.drawScreen} last: their buttons lie over the foreground and the tooltip. */
    public static boolean buttonsOnTop(Class<?> cls) {
        var version = versionOf(cls);
        return version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_2_5 || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_1
                || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_0;
    }

    /** 1.4.7 and older containers have no click modes 4 (throw), 5 (drag split, arrived in 1.5) and 6 (collect). */
    static boolean isPreDragEra(org.kylebeep.legacyconnector.api.LegacyVersion version) {
        return version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_4_7 || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_2_5 || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_3_2
                || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_1 || version == org.kylebeep.legacyconnector.api.LegacyVersion.V1_0;
    }

    /**
     * Whether a click is run by the modern algorithm instead of the mod's slotClick: a pre-1.5 override (Railcraft's) reads the drag packets
     * (slot -999, the stage mask as the button) as plain clicks outside the window and drops the carried stack, so the drag is done by the
     * host, through the legacy slots' isItemValid / stack limits.
     */
    static boolean mustRunModern(boolean preDragEra, ClickType type) {
        return preDragEra && type.ordinal() >= 4;
    }

    private boolean swapAm2SpellBook(LegacySlot slot, int button, ClickType type, Player player) {
        boolean cursor = type == ClickType.PICKUP && (button == 0 || button == 1);
        boolean hotbar = type == ClickType.SWAP && (button >= 0 && button < 9 || button == 40);
        if (!cursor && !hotbar) return false;
        var replacement = cursor ? getCarried() : player.getInventory().getItem(button);
        var book = slot.getItem();
        if (replacement.isEmpty() || replacement.getCount() > slot.getMaxStackSize(replacement) || !slot.mayPlace(replacement)
                || cursor && net.minecraft.world.item.ItemStack.isSameItemSameComponents(book, replacement)) return false;

        // Finish the outgoing recipe before inserting an item that can replace the table's recipe.
        var taken = slot.safeTake(book.getCount(), Integer.MAX_VALUE, player);
        if (taken.isEmpty()) return false;
        slot.setByPlayer(replacement);
        if (cursor) setCarried(taken);
        else player.getInventory().setItem(button, taken);
        return true;
    }

    @Override
    public boolean canTakeItemForPickAll(net.minecraft.world.item.ItemStack stack, net.minecraft.world.inventory.Slot slot) {
        if (followed.gone(slot.index)) return false;
        if (slot instanceof LegacySlot legacySlot) {
            if (legacySlot.isAm2SpellBook() || preDragEra && isPhantom(legacySlot.legacy())) return false;
            // 1.7.10's double-click collect asked the container (func_94530_a, "can merge slot"): a ghost-item grid opts out there
            if (!stack.isEmpty() && !legacy.func_94530_a(ItemStack.mcc$wrap(stack), legacySlot.legacy())) return false;
        }
        return super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean canDragTo(net.minecraft.world.inventory.Slot slot) {
        if (followed.gone(slot.index)) return false;
        if (!(slot instanceof LegacySlot legacySlot)) return super.canDragTo(slot);
        return !(preDragEra && isPhantom(legacySlot.legacy())) && legacy.canDragIntoSlot(legacySlot.legacy());
    }

    /**
     * A pre-1.5 ghost slot (a recipe or filter pattern, marked by an {@code isPhantom()} of the mod's slot class) was filled only by the
     * container's own click code: a drag would move real items into it and gathering would take its pattern out as real items.
     */
    private static boolean isPhantom(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        try {
            var method = Declared.publicMethod(slot.getClass(), "isPhantom");
            return method.getReturnType() == boolean.class && (boolean) method.invoke(slot);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.reportUnlessMissing(slot.getClass(), "isPhantom() failed, the slot counts as a real one", e);
            return false;
        }
    }

    /**
     * A shift-click of a container that overrides {@code retrySlotClick}, as 1.2.5 to 1.7.10's {@code Container.slotClick} ran it: one
     * {@code transferStackInSlot}, then, while the slot still holds the item that moved, {@code retrySlotClick} (by default another shift-click
     * of the slot, which is how vanilla repeated the transfer). Containers override it to stop the repeat or do it their own way; the
     * modern loop (repeat {@code quickMoveStack} while it moves the same item) never called it. Returns false when the modern loop should run.
     */
    private boolean legacyQuickMove(int slotId, int button, Player player) {
        if (!overridesRetrySlotClick || slotId < 0 || slotId >= slots.size()) return false;
        var slot = getSlot(slotId);
        if (!slot.mayPickup(player)) return true;
        var moved = transfer(player, slotId);
        if (!moved.isEmpty() && slot.hasItem() && slot.getItem().getItem() == moved.getItem()) legacy.retrySlotClick(slotId, button, true, legacyPlayer(player));
        return true;
    }

    /**
     * The modern game's part of a click, for {@code Container.slotClick}: false when it has none and 1.7.10's code does the whole click. A bundle on the cursor or
     * in the slot (and modern mods' items and listeners like it) answers first; a container older than 1.5 has every click done by the modern algorithm.
     */
    public boolean mcc$modernClick(int slotId, int button, int mode, EntityPlayer legacyPlayer) {
        if (mcc$runsOldClicks()) return mode == 0 && (button == 0 || button == 1) && stackedOn(slotId, button);
        if (mode == 1 && legacyQuickMove(slotId, button, player)) return true;
        var types = ClickType.values();
        super.clicked(slotId, button, mode >= 0 && mode < types.length ? types[mode] : ClickType.PICKUP, player);
        return true;
    }

    /** 1.7.10's code finds the stack on the cursor through the player's open window, so that has to be this one. */
    public boolean mcc$runsOldClicks() {
        if (preDragEra || player.containerMenu != this) return false;
        for (var slot : slots) if (slot instanceof LegacySlot old && old.isAm2SpellBook()) return false;
        return true;
    }

    /** What the modern game asks the two stacks of a click before it moves anything. */
    private boolean stackedOn(int slotId, int button) {
        if (slotId < 0 || slotId >= slots.size()) return false;
        var slot = getSlot(slotId);
        var there = slot.getItem();
        var held = getCarried();
        var action = button == 0 ? net.minecraft.world.inventory.ClickAction.PRIMARY : net.minecraft.world.inventory.ClickAction.SECONDARY;
        var cursor = net.minecraft.world.entity.SlotAccess.of(this::getCarried, this::setCarried);
        player.updateTutorialInventoryAction(held, there, action);
        if (net.neoforged.neoforge.common.CommonHooks.onItemStackedOn(held, there, slot, action, player, cursor)) return true;
        var features = player.level().enabledFeatures();
        return held.isItemEnabled(features) && held.overrideStackedOnOther(slot, action, player)
                || there.isItemEnabled(features) && there.overrideOtherStackedOnMe(held, slot, action, player, cursor);
    }

    /** The mod adds the player to the container's listeners itself (it opened the container by hand); the menu must not add another. */
    public void mcc$crafterManaged() {
        crafterAdded = true;
    }

    /** While the server hosts a container a mod opened by hand, before the mod adds its listener (see {@link #broadcastChanges}). */
    private boolean opening;

    public void mcc$setOpening(boolean opening) {
        this.opening = opening;
    }

    /** Client: the screen was built from a mod's own packet and the server's window id has not arrived yet. */
    private boolean detached;

    public boolean mcc$detached() {
        return detached;
    }

    public void mcc$setDetached(boolean detached) {
        this.detached = detached;
    }

    private static final java.lang.reflect.Field CONTAINER_ID = containerIdField();

    private static java.lang.reflect.Field containerIdField() {
        try {
            var f = AbstractContainerMenu.class.getField("containerId");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Gives a detached menu the window id the server opened its container under ({@code containerId} is final). */
    public boolean mcc$setWindowId(int id) {
        if (CONTAINER_ID == null) return false;
        try {
            CONTAINER_ID.setInt(this, id);
            if (!(legacy instanceof ModernMenuView1710)) legacy.windowId = id;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    public Container legacy() {
        return legacy;
    }

    /**
     * The client's legacy container can have other slots than the server's (a tile entity that has not arrived yet when the GUI
     * was built): the server's content packet then names slots that do not exist here. Modern code throws and disconnects; the
     * slots that exist are filled and the rest waits for its slot.
     */
    @Override
    public void initializeContents(int stateId, List<net.minecraft.world.item.ItemStack> items, net.minecraft.world.item.ItemStack carried) {
        mcc$followSlots();
        int n = Math.min(items.size(), slots.size());
        followed.forget();
        for (int i = n; i < items.size(); i++) followed.keep(i, items.get(i));
        if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "putStacksInSlots", ItemStack[].class)) {
            // 1.7.10's client applied the window-items packet through Container.putStacksInSlots (mod containers keep their own copies or filter)
            ItemStack[] all = new ItemStack[n];
            for (int i = 0; i < n; i++) all[i] = fromSync(items.get(i));
            legacy.putStacksInSlots(all);
        } else if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "putStackInSlot", int.class, ItemStack.class)) {
            for (int i = 0; i < n; i++) legacy.putStackInSlot(i, fromSync(items.get(i)));
        } else {
            for (int i = 0; i < n; i++) getSlot(i).set(items.get(i));
        }
        setCarried(carried);
    }

    /** One stack of the server's, for a slot that is there. */
    private void sent(int slot, net.minecraft.world.item.ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "putStackInSlot", int.class, ItemStack.class)) legacy.putStackInSlot(slot, fromSync(stack));
        else getSlot(slot).set(stack);
    }

    /** A stack of a server packet as the legacy stack {@code LegacySlot.set} would store. */
    private static ItemStack fromSync(net.minecraft.world.item.ItemStack stack) {
        ItemStack sizeZero = LegacySlot.sizeZeroFromSync(stack);
        return sizeZero != null ? sizeZero : ItemStack.mcc$wrap(stack);
    }

    @Override
    public void setItem(int slot, int stateId, net.minecraft.world.item.ItemStack stack) {
        mcc$followSlots();
        if (slot >= slots.size()) followed.keep(slot, stack);
        if (slot < 0 || slot >= slots.size()) return;
        // 1.7.10's client applied the set-slot packet through Container.putStackInSlot: a mod's override sees it (the shim's base stores it
        // into the slot, it never comes back here, so a super call cannot loop)
        if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "putStackInSlot", int.class, ItemStack.class)) {
            legacy.putStackInSlot(slot, fromSync(stack));
            for (int guard = 0; getStateId() != stateId && guard < 32768; guard++) incrementStateId();
            return;
        }
        super.setItem(slot, stateId, stack);
    }

    public Object clientGui() {
        return clientGui;
    }

    private EntityPlayer legacyPlayer(Player p) {
        return (EntityPlayer) EntityBridge.wrap(p);
    }

    /** The game repeats this while it answers the slot's item, so an answer without anything moved counts as "nothing". */
    @Override
    public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        return org.kylebeep.legacyconnector.core.inventory.QuickMoves.moved(slots, index, () -> transfer(player, index));
    }

    private net.minecraft.world.item.ItemStack transfer(Player player, int index) {
        if (getSlot(index) instanceof LegacySlot slot && slot.isAm2SpellBook()) {
            // AM2's shift-transfer copies the unfinished book without invoking the pickup hook.
            var book = slot.getItem();
            for (int target = slots.size() - 1; target > 0; target--) {
                var destination = getSlot(target);
                if (destination.hasItem() || !destination.mayPlace(book) || book.getCount() > destination.getMaxStackSize(book)) continue;
                var taken = slot.safeTake(book.getCount(), Integer.MAX_VALUE, player);
                if (!taken.isEmpty()) destination.setByPlayer(taken);
                return taken;
            }
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        ItemStack result = legacy.transferStackInSlot(legacyPlayer(player), index);
        legacy.mcc$transferred(result);
        return ItemStack.mcc$toModern(result);
    }

    @Override
    public boolean stillValid(Player player) {
        return legacy.canInteractWith(legacyPlayer(player));
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        legacy.onContainerClosed(legacyPlayer(player));
    }

    @Override
    public void broadcastChanges() {
        if (player instanceof ServerPlayer sp && !crafterAdded) {
            crafterAdded = true;
            ICrafting listener = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(sp) instanceof ICrafting c ? c : new Crafter(sp);
            // a container that registered the player itself (fake-player GUIs call addCraftingToCrafters) must not be added twice: "Listener already listening"
            if (!legacy.mcc$hasCrafter(listener)) legacy.addCraftingToCrafters(listener);
        }
        mcc$followSlots();
        LegacySlot.syncing(super::broadcastChanges);
        // A container whose mod registers the player itself (IC2's launchGui: openContainer = c, then addCraftingToCrafters) is hosted
        // before that call: change detection with no listener cached the first values (a BatBox's energy) without sending them, and the
        // mod sends a value again only when it changes, so the client showed 0 for a full, idle machine. From the next tick on the container is asked
        // with or without a listener, as EntityPlayerMP.onUpdate did: a container that has none sends its slots to its owner itself.
        if (!opening || legacy.mcc$hasCrafters()) legacy.detectAndSendChanges();
    }

    @Override
    public void broadcastFullState() {
        LegacySlot.syncing(super::broadcastFullState);
    }

    @Override
    public void sendAllDataToRemote() {
        LegacySlot.syncing(super::sendAllDataToRemote);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return legacy.enchantItem(legacyPlayer(player), id);
    }

    /** Server-side listener: slot syncing is modern; progress bars travel through our own payload. */
    private record Crafter(ServerPlayer player) implements ICrafting {
        @Override
        public void sendContainerAndContentsToPlayer(Container container, List items) {
        }

        @Override
        public void sendSlotContents(Container container, int slot, ItemStack stack) {
        }

        @Override
        public void sendProgressBarUpdate(Container container, int id, int value) {
            GuiBridge.sendProgressBar(player, container.windowId, id, value);
        }
    }
}
