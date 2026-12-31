package legacyconnector.v1_7_10.codechicken.nei.api;

import legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IUsageHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;

/** NEI's public registration API, recorded for the JEI bridge. GUI overlay handlers become JEI recipe transfers. */
public class API {
    /** An entry of NEI's options screen: put into its list, which gives the option its names and its config tag. The screen itself is never shown. */
    public static void addOption(legacyconnector.v1_7_10.codechicken.nei.config.Option option) {
        legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig.getOptionList().addOption(option);
    }

    /** A layout of NEI's overlay, found again by its id; the recipe viewer lays out its own overlay. */
    public static void addLayoutStyle(int styleID, LayoutStyle style) {
        legacyconnector.v1_7_10.codechicken.nei.LayoutManager.layoutStyles.put(styleID, style);
    }

    public static void registerRecipeHandler(ICraftingHandler handler) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.GuiCraftingRecipe.registerRecipeHandler(handler);
    }

    public static void registerUsageHandler(IUsageHandler handler) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.GuiUsageRecipe.registerUsageHandler(handler);
    }

    /** Draws the fluid by a renderer of its own in tanks; null takes it away. */
    public static void registerFluidRenderer(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid, IFluidRenderer renderer) {
        legacyconnector.v1_7_10.codechicken.nei.item.FluidDrawer.registerFluidRenderer(fluid, renderer);
    }

    public static void hideItem(ItemStack stack) {
        ItemInfo.hiddenItems.add(stack);
    }

    public static void hideItem(Item item) {
        if (item != null) hideItem(legacyconnector.v1_7_10.codechicken.nei.ItemStackMap.wildcard(item));
    }

    /** Groups items under a named subset of NEI's item panel; JEI has none, so the range is accepted and ignored. */
    public static void addSetRange(String name, legacyconnector.v1_7_10.codechicken.nei.MultiItemRange range) {
    }

    /** Adds a stack with NBT to the item list. */
    public static void addNBTItem(ItemStack stack) {
        addItemListEntry(stack);
    }

    /** Adds a range to a named NEI subset (accepted and ignored: JEI has no subsets). */
    public static void addToRange(String name, legacyconnector.v1_7_10.codechicken.nei.MultiItemRange range) {
    }

    /** NEI 1.6: lists exactly these stacks of the item with this legacy id. */
    public static void setItemDamageVariants(int id, java.util.Collection<ItemStack> variants) {
        NeiBridge.setVariants(Item.getItemById(id), variants);
    }

    /** Lists the stack. The item's own subtypes are only listed while no mod gives stacks for it. */
    public static void addItemListEntry(ItemStack stack) {
        ItemInfo.itemOverrides.put(stack.getItem(), stack);
    }

    /** A further stack of the item in the item list, beside those its creative tabs list. */
    public static void addItemVariant(Item item, ItemStack variant) {
        ItemInfo.itemVariants.put(item, variant);
    }

    /** Lists exactly these stacks of the item; none or null lists its own subtypes again. */
    public static void setItemListEntries(Item item, Iterable<ItemStack> entries) {
        ItemInfo.itemOverrides.replaceValues(item, entries == null ? java.util.List.of() : entries);
    }

    /** Further names the search finds the stack by; none: it has none any more. */
    public static void setAliases(ItemStack stack, String... aliases) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String a : aliases) if (a != null && !a.trim().isEmpty()) names.add(a.trim());
        if (names.isEmpty()) ItemInfo.itemAliases.remove(stack);
        else ItemInfo.itemAliases.put(stack, names);
    }

    /** A key binding of the later NEI, whose keys may hold modifiers. */
    public static void addHashBind(String name, int defaultKey) {
        legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig.addKeyBinding(name, defaultKey);
    }

    public static void addFastTransferExemptSlot(Class<? extends legacyconnector.v1_7_10.net.minecraft.inventory.Slot> slot) {
        ItemInfo.fastTransferExemptions.add(slot);
    }

    /** The name shown for the stack, found as {@link legacyconnector.v1_7_10.codechicken.nei.ItemStackMap} finds its keys. */
    public static void setOverrideName(ItemStack stack, String name) {
        ItemInfo.nameOverrides.put(stack, name);
    }

    public static void setMaxDamageException(int id, int maxDamage) {
    }

    public static void registerGuiOverlay(Class<? extends GuiContainer> gui, String identifier) {
        registerGuiOverlay(gui, identifier, 5, 11);
    }

    public static void registerGuiOverlay(Class<? extends GuiContainer> gui, String identifier, int x, int y) {
        registerGuiOverlay(gui, identifier, new legacyconnector.v1_7_10.codechicken.nei.OffsetPositioner(x, y));
    }

    public static void registerGuiOverlay(Class<? extends GuiContainer> gui, String identifier, IStackPositioner positioner) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeInfo.registerGuiOverlay(gui, identifier, positioner);
    }

    /** Names the block under the cursor in NEI's highlight tooltip (recorded for {@link ItemInfo#getIdentifierItems}). */
    public static void registerHighlightIdentifier(legacyconnector.v1_7_10.net.minecraft.block.Block block, IHighlightHandler handler) {
        ItemInfo.highlightIdentifiers.computeIfAbsent(block, b -> new java.util.ArrayList<>()).add(handler);
    }

    public static void registerHighlightHandler(IHighlightHandler handler, ItemInfo.Layout... layouts) {
        ItemInfo.highlightHandlers.add(handler);
    }

    /** A named item subset in NEI's list (the JEI bridge has no subset menu). */
    public static void addSubset(String name, ItemFilter filter) {
    }

    /** {@link #addSubset(String, ItemFilter)} of the stacks (read at once, a null list fails as in NEI). */
    public static void addSubset(String name, Iterable<ItemStack> items) {
        legacyconnector.v1_7_10.codechicken.nei.ItemStackSet set = new legacyconnector.v1_7_10.codechicken.nei.ItemStackSet();
        for (ItemStack item : items) set.add(item);
        addSubset(name, set);
    }

    /** A provider of item filters for the search text, see {@link legacyconnector.v1_7_10.codechicken.nei.SearchField#searchProviders}. */
    public static void addSearchProvider(legacyconnector.v1_7_10.codechicken.nei.SearchField.ISearchProvider provider) {
        legacyconnector.v1_7_10.codechicken.nei.SearchField.searchProviders.add(provider);
    }

    /** The later NEI's kind of provider, see {@link legacyconnector.v1_7_10.codechicken.nei.SearchField#searchParser}. */
    public static void addSearchProvider(legacyconnector.v1_7_10.codechicken.nei.SearchTokenParser.ISearchParserProvider provider) {
        legacyconnector.v1_7_10.codechicken.nei.SearchField.searchParser.addProvider(provider);
    }

    public static void registerStackStringifyHandler(IStackStringifyHandler handler) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo.stackStringifyHandlers.add(handler);
    }

    /** NEI 1.4.7 / 1.5.2: the root tag of a mod's subsets in the item panel's tree (kept, nothing draws it under JEI). */
    private static final legacyconnector.v1_7_10.codechicken.nei.SubSetRangeTag RANGE_ROOT = new legacyconnector.v1_7_10.codechicken.nei.SubSetRangeTag("root");

    public static legacyconnector.v1_7_10.codechicken.nei.SubSetRangeTag getRangeTag(String name) {
        return RANGE_ROOT.getTag(name);
    }

    /** NEI 1.4.7 / 1.5.2: hides a collection of item ids (JEI hides every damage value of the items too); stacks and items are accepted as well. */
    public static void hideItems(java.util.Collection<?> items) {
        if (items == null) return;
        for (Object o : items) {
            if (o instanceof Integer id) hideItem(legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id));
            else if (o instanceof ItemStack stack) hideItem(stack);
            else if (o instanceof Item item) hideItem(item);
        }
    }

    /** NEI 1.4.7 / 1.5.2: a key binding by name, description and default key (JEI's input is its own; accepted and ignored). */
    public static void addKeyBind(String id, String description, int defaultKey) {
    }

    public static void addKeyBind(String name, int defaultKey) {
        legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig.addKeyBinding(name, defaultKey);
    }

    public static void registerGuiOverlayHandler(Class<? extends GuiContainer> gui, IOverlayHandler handler, String identifier) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeInfo.registerOverlayHandler(gui, handler, identifier);
    }

    public static void registerBookmarkContainerHandler(Class<? extends GuiContainer> gui, IBookmarkContainerHandler handler) {
        legacyconnector.v1_7_10.codechicken.nei.BookmarkContainerInfo.registerBookmarkContainerHandler(gui, handler);
    }

    public static void registerNEIGuiHandler(INEIGuiHandler handler) {
        GuiInfo.guiHandlers.add(handler);
        NeiBridge.registerGuiHandler(handler);
    }

    /** Where the GUI has the recipe area of its handlers (their transfer rectangles count from there), when it is not 5, 11. */
    public static void setGuiOffset(Class<? extends GuiContainer> gui, int x, int y) {
        legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeInfo.setGuiOffset(gui, x, y);
    }

    /**
     * The machines that run a handler's recipes (NEI's later {@code RecipeCatalysts}, keyed by the handler's overlay id or class
     * name): the JEI category's icon and catalysts.
     */
    public static void addRecipeCatalyst(ItemStack stack, String handlerId) {
        NeiBridge.addCatalyst(handlerId, stack);
    }

    public static void addRecipeCatalyst(ItemStack stack, String handlerId, int priority) {
        NeiBridge.addCatalyst(handlerId, stack);
    }

    public static void addRecipeCatalyst(java.util.List<ItemStack> stacks, String handlerId) {
        if (stacks != null) for (ItemStack s : stacks) NeiBridge.addCatalyst(handlerId, s);
    }

    public static void addRecipeCatalyst(ItemStack stack, legacyconnector.v1_7_10.codechicken.nei.recipe.IRecipeHandler handler) {
        NeiBridge.addCatalyst(NeiBridge.handlerId(handler), stack);
    }

    public static void removeRecipeCatalyst(ItemStack stack, String handlerId) {
        NeiBridge.removeCatalyst(handlerId, stack);
    }

    /** NEI sorted the recipes of a lookup by these; the recipe viewer keeps its own order and never asks. */
    public static void registerRecipeOutputMatcher(IRecipeOutputMatcher.Provider provider) {
    }
}
