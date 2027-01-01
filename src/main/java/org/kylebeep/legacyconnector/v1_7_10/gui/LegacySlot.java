package org.kylebeep.legacyconnector.v1_7_10.gui;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Modern slot delegating every decision to a legacy slot (custom validation, stack limits, pickup hooks). */
public final class LegacySlot extends Slot {
    private final legacyconnector.v1_7_10.net.minecraft.inventory.Slot captured;
    private final legacyconnector.v1_7_10.net.minecraft.inventory.Container container;
    private final int place;

    public LegacySlot(legacyconnector.v1_7_10.net.minecraft.inventory.Slot legacy) {
        this(null, -1, legacy);
    }

    /** The slot at {@code place} of the container's {@code inventorySlots}. */
    public LegacySlot(legacyconnector.v1_7_10.net.minecraft.inventory.Container container, int place,
            legacyconnector.v1_7_10.net.minecraft.inventory.Slot legacy) {
        super(LegacyInventoryContainer.of(legacy.inventory), legacy.getSlotIndex(), legacy.xDisplayPosition, legacy.yDisplayPosition);
        this.captured = legacy;
        this.container = container;
        this.place = place;
    }

    /**
     * The container's slot at this place now, as 1.7.10 addressed slots (clicks and syncing went through {@code inventorySlots.get(n)}): a container
     * that lays its slots out anew while it is open (scrolling, a search field) puts new slot objects there, and the one captured when the menu was
     * made would go on showing the old contents.
     */
    public legacyconnector.v1_7_10.net.minecraft.inventory.Slot legacy() {
        if (container != null && place < container.inventorySlots.size()
                && container.inventorySlots.get(place) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.Slot now) return now;
        return captured;
    }

    boolean isAm2SpellBook() {
        return legacy().getClass().getName().equals("am2.containers.slots.SlotInscriptionTable")
                && getItem().is(net.minecraft.world.item.Items.WRITTEN_BOOK);
    }

    private static EntityPlayer player(Player p) {
        return (EntityPlayer) EntityBridge.wrap(p);
    }

    /** Marks a synced stack that stands for a legacy stack of size 0 (CUSTOM_DATA key; removed again on the receiving side). */
    static final String SIZE_ZERO_KEY = "legacyconnector:size0";
    private static final ThreadLocal<Boolean> SYNCING = new ThreadLocal<>();

    /** Runs a menu's slot syncing: meanwhile a slot holding a legacy stack of size 0 reports it as a marked stack of one (see {@link #getItem}). */
    static void syncing(Runnable sync) {
        Boolean before = SYNCING.get();
        SYNCING.set(Boolean.TRUE);
        try {
            sync.run();
        } finally {
            if (before == null) SYNCING.remove();
            else SYNCING.set(before);
        }
    }

    private static final ThreadLocal<Boolean> SHOWING = new ThreadLocal<>();

    /**
     * Runs a screen's drawing of a slot or of its tooltip: meanwhile a slot a mod put a stack of size 0 into reports it as a stack of one. 1.7.10 drew such a stack
     * without a number and named it (the recipe of an automatic crafting table); the modern screen takes it for an empty slot.
     */
    public static void showing(Runnable draw) {
        Boolean before = SHOWING.get();
        SHOWING.set(Boolean.TRUE);
        try {
            draw.run();
        } finally {
            if (before == null) SHOWING.remove();
            else SHOWING.set(before);
        }
    }

    /** The stack for a slot packet the mod sends itself: a stack of size 0 goes as the menu's own syncing sends it. */
    public static net.minecraft.world.item.ItemStack forSync(ItemStack stack) {
        net.minecraft.world.item.ItemStack modern = ItemStack.mcc$toModern(stack);
        return stack != null && modern.isEmpty() ? sizeZeroForSync(stack, modern) : modern;
    }

    @Override
    public net.minecraft.world.item.ItemStack getItem() {
        try {
            ItemStack stack = legacy().getStack();
            net.minecraft.world.item.ItemStack modern = ItemStack.mcc$toModern(stack);
            if (modern.isEmpty() && stack != null && SYNCING.get() != null) return sizeZeroForSync(stack, modern);
            if (modern.isEmpty() && stack != null && SHOWING.get() != null && stack.mcc$showsOnly()) return stack.mcc$displayStack();
            return modern;
        } catch (RuntimeException | LinkageError e) {
            // a slot whose inventory is smaller than the container assumed (client/server mismatch) shows as empty
            logOnce(e);
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    private boolean logged;

    private void logOnce(Throwable e) {
        if (!logged) {
            logged = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("Legacy slot {} of {} cannot be read: {}", legacy().slotNumber, legacy().getClass().getName(), e.toString());
        }
    }

    /**
     * 1.7.10 synced a slot's stack of size 0 with its item (Applied Energistics opens its crafting amount screen with the craftable
     * entry, a stack of size 0, in a slot; "Begin" sends that slot's stack as the request). A modern stack of size 0 is empty and synced
     * as nothing, so the client's slot was empty and the request carried no item (#359). The sync carries a stack of one with a marker.
     */
    private static net.minecraft.world.item.ItemStack sizeZeroForSync(ItemStack stack, net.minecraft.world.item.ItemStack modern) {
        if (ItemStack.mcc$get$stackSize(stack) != 0) return modern;
        net.minecraft.world.item.ItemStack shown = stack.mcc$displayStack();
        if (shown.isEmpty()) return modern;
        shown = shown.copy();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, shown,
                tag -> tag.putBoolean(SIZE_ZERO_KEY, true));
        return shown;
    }

    /** A synced stack that stands for a legacy stack of size 0 (see {@link #sizeZeroForSync}), as that stack; null for any other stack. */
    static ItemStack sizeZeroFromSync(net.minecraft.world.item.ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(SIZE_ZERO_KEY)) return null;
        net.minecraft.world.item.ItemStack plain = stack.copy();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, plain, tag -> tag.remove(SIZE_ZERO_KEY));
        ItemStack wrapped = ItemStack.mcc$wrap(plain);
        if (wrapped == null) return null;
        ItemStack legacyStack = wrapped.copy();
        ItemStack.mcc$set$stackSize(legacyStack, 0);
        return legacyStack;
    }

    @Override
    public void set(net.minecraft.world.item.ItemStack stack) {
        ItemStack sizeZero = sizeZeroFromSync(stack);
        legacy().putStack(sizeZero != null ? sizeZero : ItemStack.mcc$wrap(stack));
    }

    @Override
    public void setByPlayer(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemStack previous) {
        set(stack);
    }

    @Override
    public net.minecraft.world.item.ItemStack remove(int amount) {
        return ItemStack.mcc$toModern(legacy().decrStackSize(amount));
    }

    @Override
    public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
        return legacy().isItemValid(ItemStack.mcc$wrap(stack));
    }

    @Override
    public int getMaxStackSize() {
        return legacy().getSlotStackLimit();
    }

    @Override
    public boolean mayPickup(Player player) {
        Boolean hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.SLOT_TAKE.listed() ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.slotTake(legacy(), player) : null;
        if (hooked != null) return hooked;
        return legacy().canTakeStack(player(player));
    }

    @Override
    public void onTake(Player player, net.minecraft.world.item.ItemStack stack) {
        // 1.7.10 gave a click's whole cursor, also when what was taken went onto the same item there
        if (container != null && container.mcc$menu instanceof LegacyMenu menu) stack = menu.mcc$given(stack);
        legacy().onPickupFromSlot(player(player), ItemStack.mcc$wrap(stack));
    }

    @Override
    public void setChanged() {
        legacy().onSlotChanged();
    }

    /**
     * 1.7.10 drew every slot and let it be clicked, one that cannot be hovered too: that one only had no light and no tooltip ({@link #isHighlightable}).
     * A view of one of the game's own slots stands for what that one says.
     */
    @Override
    public boolean isActive() {
        var slot = legacy();
        return !(slot instanceof MenuParts1710.ViewSlot || slot instanceof MenuParts1710.ResultView) || slot.canBeHovered();
    }

    @Override
    public boolean isHighlightable() {
        return legacy().canBeHovered();
    }

    /**
     * The icon an empty slot shows: 1.7.10's {@code getBackgroundIconIndex()} (armor slots return {@code ItemArmor.func_94602_b}'s outlines,
     * mods' slots their own icon). Legacy item and block icons are sprites of the modern block atlas, so the icon's sprite id is drawn
     * from there; an icon on a texture of the mod's own ({@code setBackgroundIconTexture} to a plain PNG) has no atlas sprite and shows nothing.
     */
    @Override
    public com.mojang.datafixers.util.Pair<net.minecraft.resources.ResourceLocation, net.minecraft.resources.ResourceLocation> getNoItemIcon() {
        try {
            legacyconnector.v1_7_10.net.minecraft.util.IIcon icon = legacy().getBackgroundIconIndex();
            if (icon == null) return null;
            var texture = legacy().getBackgroundIconTexture();
            if (texture != null && !texture.getResourcePath().startsWith("textures/atlas/")) return null;
            String name = icon.mcc$modernName(texture != null && texture.getResourcePath().endsWith("blocks.png"));
            if (name == null || name.isEmpty()) return null;
            var sprite = net.minecraft.resources.ResourceLocation.tryParse(name);
            return sprite == null ? null : com.mojang.datafixers.util.Pair.of(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS, sprite);
        } catch (RuntimeException | LinkageError e) {
            logOnce(e);
            return null;
        }
    }
}
