package legacyconnector.v1_7_10.codechicken.nei.api;

import com.google.common.collect.ArrayListMultimap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.codechicken.nei.ItemStackSet;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;

/** NEI's item information: block highlight handlers (who names the block under the cursor). */
public class ItemInfo {
    public enum Layout {
        HEADER, BODY, FOOTER
    }

    public static final Map<Block, List<IHighlightHandler>> highlightIdentifiers = new LinkedHashMap<>();
    public static final List<IHighlightHandler> highlightHandlers = new ArrayList<>();

    /**
     * The stacks taken out of the item list. Mods add to it, ask it and take stacks out again while the game runs (an item that shows by a
     * setting): the recipe viewer follows every change.
     */
    public static final ItemStackSet hiddenItems = new ItemStackSet() {
        @Override
        public synchronized void put(ItemStack key, ItemStack value) {
            super.put(key, value);
            NeiBridge.hiddenChanged();
        }

        @Override
        public synchronized ItemStack remove(ItemStack key) {
            ItemStack old = super.remove(key);
            if (old != null) NeiBridge.hiddenChanged();
            return old;
        }

        @Override
        public synchronized void clear() {
            super.clear();
            NeiBridge.hiddenChanged();
        }

        @Override
        public synchronized ItemStack get(ItemStack key) {
            return super.get(key);
        }

        @Override
        public synchronized List<ItemStack> keys() {
            return super.keys();
        }
    };

    /** Names mods gave to stacks ({@code API.setOverrideName}). */
    public static final legacyconnector.v1_7_10.codechicken.nei.ItemStackMap<String> nameOverrides = new legacyconnector.v1_7_10.codechicken.nei.ItemStackMap<>();

    /** The name a mod gave to the stack, null for none. */
    public static String getNameOverride(ItemStack stack) {
        return nameOverrides.get(stack);
    }

    /** The stacks mods list for an item in place of its own subtypes ({@code API.addItemListEntry, setItemListEntries}). */
    public static final ArrayListMultimap<Item, ItemStack> itemOverrides = ArrayListMultimap.create();

    public static List<ItemStack> getItemOverrides(Item item) {
        return itemOverrides.get(item);
    }

    /** Further names of a stack for the search ({@code API.setAliases}). */
    public static final legacyconnector.v1_7_10.codechicken.nei.ItemStackMap<List<String>> itemAliases = new legacyconnector.v1_7_10.codechicken.nei.ItemStackMap<>();

    /** Slot classes the fast transfer leaves alone ({@code API.addFastTransferExemptSlot}). */
    public static final java.util.HashSet<Class<? extends legacyconnector.v1_7_10.net.minecraft.inventory.Slot>> fastTransferExemptions = new java.util.HashSet<>();

    /** Further stacks of an item in the item list ({@code API.addItemVariant}). */
    public static final ArrayListMultimap<Item, ItemStack> itemVariants = ArrayListMultimap.create();

    /** Whether the stack is left out of the item list ({@code API.hideItem}). */
    public static boolean isHidden(ItemStack stack) {
        return hiddenItems.contains(stack);
    }

    /** Whether every stack of the item is. */
    public static boolean isHidden(Item item) {
        return hiddenItems.containsAll(item);
    }

    /** The stacks that identify the target, from the highlight handlers: those of every block (the null key) first, then those of its block. */
    public static ArrayList<ItemStack> getIdentifierItems(World world, EntityPlayer player, MovingObjectPosition hit) {
        ArrayList<ItemStack> items = new ArrayList<>();
        if (hit == null || world == null) return items;
        Block block = world.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        List<IHighlightHandler> handlers = new ArrayList<>();
        List<IHighlightHandler> everyBlock = highlightIdentifiers.get(null);
        if (everyBlock != null) handlers.addAll(everyBlock);
        List<IHighlightHandler> ofBlock = block == null ? null : highlightIdentifiers.get(block);
        if (ofBlock != null) handlers.addAll(ofBlock);
        for (IHighlightHandler h : handlers) {
            ItemStack s = h.identifyHighlight(world, player, hit);
            if (s != null) items.add(s);
        }
        return items;
    }

    /** The tooltip lines the highlight handlers add for the stack (header, body, footer in order). */
    public static List<String> getText(ItemStack itemStack, World world, EntityPlayer player, MovingObjectPosition hit) {
        List<String> lines = new ArrayList<>();
        for (Layout layout : Layout.values()) {
            for (IHighlightHandler h : highlightHandlers) lines = h.handleTextData(itemStack, world, player, hit, lines, layout);
        }
        return lines;
    }

    /** What a search looks through: the whole tooltip in small letters. */
    public static String getSearchName(ItemStack stack) {
        return legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager.concatenatedDisplayName(stack, true).toLowerCase();
    }
}
