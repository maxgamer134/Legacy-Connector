package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.IContainerListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.core.inventory.FollowedSlots;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/**
 * Modern menu hosting a 1.12.2 {@link Container}. Clicking, dragging and slot syncing are modern (through {@link LegacySlot1122}s);
 * shift-click, validity, closing, menu buttons and progress bars call the legacy container. Progress bars travel as vanilla container
 * data packets, which arrive here in {@link #setData} and go to the client container's {@code updateProgressBar}.
 */
public class LegacyMenu1122 extends AbstractContainerMenu {
    private final Container legacy;
    /** Client only: the legacy GuiContainer this menu was created for. */
    private final Object clientGui;
    private final Player player;
    private boolean listenerAdded;
    /** Whether the legacy container class overrides slotClick: every click then goes through it (it may swallow or rewrite them). */
    private final boolean overridesSlotClick;
    private boolean inSlotClick;

    public LegacyMenu1122(MenuType<?> type, int windowId, Inventory playerInventory, Container legacy, Object clientGui) {
        super(type, windowId);
        this.legacy = legacy;
        this.clientGui = clientGui;
        this.player = playerInventory.player;
        this.overridesSlotClick = overrides(legacy, "slotClick", int.class, int.class, ClickType.class, EntityPlayer.class);
        legacy.windowId = windowId;
        legacy.mcc$menu = this;
        this.followed = new FollowedSlots(this, () -> legacy.inventorySlots.size(), i -> addSlot(new LegacySlot1122(legacy, i, legacy.inventorySlots.get(i))), this::sent);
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

    /** True if a class below the shim overrides the named method. */
    public static boolean overrides(Object obj, String name, Class<?>... params) {
        for (Class<?> c = obj.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, params)) return true;
        }
        return false;
    }

    /** The mod adds the player to the container's listeners itself (it opened the container by hand); the menu must not add the player first. */
    public void mcc$listenerManaged() {
        listenerAdded = true;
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

    /** Gives a menu the window id the server opened its container under ({@code containerId} is final); false when that is not possible. */
    public boolean mcc$setWindowId(int id) {
        if (CONTAINER_ID == null) return false;
        try {
            CONTAINER_ID.setInt(this, id);
            legacy.windowId = id;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Whether the mod's container handles slot clicks itself ({@code slotClick} overridden). */
    public boolean mcc$handlesClicks() {
        return overridesSlotClick;
    }

    public Container legacy() {
        return legacy;
    }

    public Object clientGui() {
        return clientGui;
    }

    private static EntityPlayer legacyPlayer(Player p) {
        return EntityBridge1122.wrap(p) instanceof EntityPlayer ep ? ep : null;
    }

    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        followed.clickStarts();
        try {
            if (!followed.gone(slotId)) click(slotId, button, type, player);
        } finally {
            followed.clickEnds();
        }
    }

    private void click(int slotId, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        if (!overridesSlotClick || inSlotClick) {
            try {
                if (slotId < slots.size()) modernClick(slotId, button, type, player); // a slot that went away under the pointer
            } finally {
                // an inventory backed by an item's tag (a bag, a gauntlet) wrote its slots into that stack: it reaches the modern stack now
                if (!inSlotClick) Stacks1122.flushViews();
            }
            return;
        }
        inSlotClick = true;
        try {
            legacy.slotClick(slotId, button, ClickType.mcc$of(type), legacyPlayer(player));
        } finally {
            inSlotClick = false;
            Stacks1122.flushViews();
        }
    }

    /** The modern click algorithm, for {@code Container.slotClick} to fall back to. */
    public void mcc$modernClick(int slotId, int button, ClickType type) {
        modernClick(slotId, button, type == null ? net.minecraft.world.inventory.ClickType.PICKUP : type.mcc$modern(), player);
    }

    /** The kind of click the modern algorithm is at, null outside of one. */
    private net.minecraft.world.inventory.ClickType clicking;

    private void modernClick(int slotId, int button, net.minecraft.world.inventory.ClickType type, Player player) {
        var before = clicking;
        clicking = type;
        try {
            super.clicked(slotId, button, type, player);
        } finally {
            clicking = before;
        }
    }

    /**
     * The stack 1.12.2's {@code Container.slotClick} gives {@code Slot.onTake} where today's game gives {@code taken}: a plain click the whole stack in
     * the hand, also when it held some before; a double click one that is in the hand already, so a stack of its own that nobody keeps (today's
     * game adds its count to the hand only afterwards); a number key and a throw the same as today.
     */
    net.minecraft.world.item.ItemStack mcc$given(net.minecraft.world.item.ItemStack taken) {
        if (clicking == net.minecraft.world.inventory.ClickType.PICKUP && !getCarried().isEmpty()) return getCarried();
        return clicking == net.minecraft.world.inventory.ClickType.PICKUP_ALL ? taken.copy() : taken;
    }

    /**
     * The client's legacy container can have other slots than the server's (a tile entity that has not arrived yet when the GUI was
     * built): the slots that exist are filled and the rest ignored instead of disconnecting.
     */
    /** Per container class: which of the packet-side and drag hooks a mod overrides (asked per packet and per click). */
    private static final ClassValue<boolean[]> HOOKS = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {
                Hosts1122.overrides(type, "setAll", List.class),
                Hosts1122.overrides(type, "putStackInSlot", int.class, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class),
                Hosts1122.overrides(type, "canDragIntoSlot", legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class)};
        }
    };

    /**
     * The client's legacy container can have other slots than the server's (a tile entity that has not arrived yet when the GUI was
     * built): the slots that exist are filled and the rest waits for its slot instead of disconnecting. 1.12's client applied the window-items
     * packet through {@code Container.setAll} (the base stores into the slots and never comes back here, so a super call cannot loop).
     */
    @Override
    public void initializeContents(int stateId, List<net.minecraft.world.item.ItemStack> items, net.minecraft.world.item.ItemStack carried) {
        mcc$followSlots();
        boolean[] hooks = HOOKS.get(legacy.getClass());
        int n = Math.min(items.size(), slots.size());
        followed.forget();
        for (int i = n; i < items.size(); i++) followed.keep(i, items.get(i));
        if (hooks[0]) {
            List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> all = new java.util.ArrayList<>(n);
            for (int i = 0; i < n; i++) all.add(Stacks1122.fromModern(items.get(i)));
            legacy.setAll(all);
        } else if (hooks[1]) {
            for (int i = 0; i < n; i++) legacy.putStackInSlot(i, Stacks1122.fromModern(items.get(i)));
        } else {
            for (int i = 0; i < n; i++) getSlot(i).set(items.get(i));
        }
        setCarried(carried);
    }

    /** One stack of the server's, for a slot that is there. */
    private void sent(int slot, net.minecraft.world.item.ItemStack stack) {
        if (HOOKS.get(legacy.getClass())[1]) legacy.putStackInSlot(slot, Stacks1122.fromModern(stack));
        else getSlot(slot).set(stack);
    }

    /** The set-slot packet went through {@code Container.putStackInSlot} (a mod's override sees it). */
    @Override
    public void setItem(int slot, int stateId, net.minecraft.world.item.ItemStack stack) {
        mcc$followSlots();
        if (slot >= slots.size()) followed.keep(slot, stack);
        if (slot < 0 || slot >= slots.size()) return;
        if (HOOKS.get(legacy.getClass())[1]) {
            legacy.putStackInSlot(slot, Stacks1122.fromModern(stack));
            for (int guard = 0; getStateId() != stateId && guard < 32768; guard++) incrementStateId();
            return;
        }
        super.setItem(slot, stateId, stack);
    }

    @Override
    public boolean canDragTo(net.minecraft.world.inventory.Slot slot) {
        if (followed.gone(slot.index)) return false;
        if (HOOKS.get(legacy.getClass())[2] && slot instanceof LegacySlot1122 s) return legacy.canDragIntoSlot(s.legacy());
        return super.canDragTo(slot);
    }

    /** 1.12.2's double click asked the container, and not only a mod's own: the game's workbench keeps its result slot out of it. */
    @Override
    public boolean canTakeItemForPickAll(net.minecraft.world.item.ItemStack stack, net.minecraft.world.inventory.Slot slot) {
        if (followed.gone(slot.index)) return false;
        if (slot instanceof LegacySlot1122 s && !legacy.canMergeSlot(Stacks1122.fromModern(stack), s.legacy())) return false;
        return super.canTakeItemForPickAll(stack, slot);
    }

    /** A progress bar value from the server's {@code sendWindowProperty}. */
    @Override
    public void setData(int id, int value) {
        legacy.updateProgressBar(id, value);
    }

    /** The game repeats this while it answers the slot's item, so an answer without anything moved counts as "nothing". */
    @Override
    public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        return org.kylebeep.legacyconnector.core.inventory.QuickMoves.moved(slots, index, () -> transfer(player, index));
    }

    private net.minecraft.world.item.ItemStack transfer(Player player, int index) {
        EntityPlayer p = legacyPlayer(player);
        if (p == null) return net.minecraft.world.item.ItemStack.EMPTY;
        var result = legacy.transferStackInSlot(p, index);
        legacy.mcc$transferred(index, result);
        return result == null ? net.minecraft.world.item.ItemStack.EMPTY : Stacks1122.toModern(result);
    }

    @Override
    public boolean stillValid(Player player) {
        EntityPlayer p = legacyPlayer(player);
        return p != null && legacy.canInteractWith(p);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        EntityPlayer p = legacyPlayer(player);
        if (p != null) {
            if (p instanceof IContainerListener l) legacy.removeListener(l);
            legacy.onContainerClosed(p);
            Stacks1122.flushViews();
        }
    }

    @Override
    public void broadcastChanges() {
        if (player instanceof ServerPlayer sp && !listenerAdded) {
            listenerAdded = true;
            if (EntityBridge1122.wrap(sp) instanceof IContainerListener l) {
                if (!legacy.mcc$hasListener(l)) {
                    legacy.addListener(l);
                }
            }
        }
        mcc$followSlots();
        super.broadcastChanges();
        // The base container isolates each listener. Do not mask failures from slot reads or a container override here.
        legacy.detectAndSendChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        EntityPlayer p = legacyPlayer(player);
        return p != null && legacy.enchantItem(p, id);
    }
}
