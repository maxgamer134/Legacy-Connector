package org.kylepitcock.legacyconnector.v1_11_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a Minecraft 1.11.2 mod calls that the 1.12.2 shim does not have, and what the bridge methods of {@code forward/1.11.2/bridge-methods.tsv} call
 * (the loader's {@code ForwardRedirects} and {@code BridgeMethods} rewrite the mod's bytecode to point here; see docs/wiki/Legacy-1.11.2.md).
 *
 * <p>Registration: 1.11 registered in preInit with {@code GameRegistry.register}, 1.12 only in registry events. Here the entry goes straight into
 * the typed registry (the registry then bridges it exactly as it does for an event handler), so the order a mod registered in is kept and a lookup
 * right after the call finds it. Recipes in code are named after their mod and output, as 1.12 required recipes to be.</p>
 */
public final class Redirects1112 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.11.2");
    private static final AtomicInteger RECIPE_COUNTER = new AtomicInteger();

    private Redirects1112() {}

    // ------------------------------------------------------------------ registration

    /** {@code GameRegistry.register(entry)}: the entry must carry its registry name. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistryEntry register(IForgeRegistryEntry entry) {
        if (entry == null) return null;
        IForgeRegistry registry = GameRegistry.findRegistry((Class) entry.getRegistryType());
        if (registry == null) {
            LOG.warn("No registry for {} ({}); not registered", entry.getRegistryName(), entry.getClass().getName());
            return entry;
        }
        registry.register(entry);
        return entry;
    }

    /** {@code GameRegistry.register(entry, name)}: names the entry first. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistryEntry register(IForgeRegistryEntry entry, ResourceLocation name) {
        if (entry == null) return null;
        entry.setRegistryName(name);
        return register(entry);
    }

    // ------------------------------------------------------------------ recipes in code

    private static ResourceLocation nameFor(ItemStack output) {
        String path = "recipe";
        if (output != null && !output.isEmpty() && output.getItem().getRegistryName() != null) path = output.getItem().getRegistryName().getPath();
        String mod = IForgeRegistryEntry.Impl.mcc$activeModId();
        return new ResourceLocation(mod, path + "_" + RECIPE_COUNTER.incrementAndGet());
    }

    /** {@code GameRegistry.addRecipe(IRecipe)} and {@code CraftingManager.addRecipe(IRecipe)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addRecipe(IRecipe recipe) {
        if (recipe == null) return;
        if (recipe.getRegistryName() == null) recipe.setRegistryName(nameFor(recipe.getRecipeOutput()));
        ((IForgeRegistry) GameRegistry.findRegistry((Class) IRecipe.class)).register(recipe);
    }

    /** {@code GameRegistry.addRecipe(ItemStack, Object...)}: a shaped recipe that also reads ore dictionary names. */
    public static void addShapedRecipe0(ItemStack output, Object[] params) {
        GameRegistry.addShapedRecipe(nameFor(output), null, output, params);
    }

    /** {@code GameRegistry.addShapedRecipe(ItemStack, Object...)}. */
    public static IRecipe addShapedRecipe(ItemStack output, Object[] params) {
        ResourceLocation name = nameFor(output);
        ShapedOreRecipe recipe = new ShapedOreRecipe(null, output, params);
        recipe.setRegistryName(name);
        addRecipe(recipe);
        return recipe;
    }

    /** {@code GameRegistry.addShapelessRecipe(ItemStack, Object...)}. */
    public static void addShapelessRecipe0(ItemStack output, Object[] params) {
        ShapelessOreRecipe recipe = new ShapelessOreRecipe(null, output, params);
        recipe.setRegistryName(nameFor(output));
        addRecipe(recipe);
    }

    // CraftingManager.getInstance() and the instance methods a mod calls on it. The instance is never used: the methods are static in 1.12.

    /** {@code CraftingManager.getInstance()}: there is no instance in 1.12; the receiver of the redirected calls is ignored. */
    public static CraftingManager craftingManager() {
        return null;
    }

    /** {@code CraftingManager.getInstance().getRecipeList()}: a snapshot of the recipes (removing from it does not remove the recipe). */
    public static List<IRecipe> getRecipeList(Object manager) {
        List<IRecipe> out = new ArrayList<>();
        for (IRecipe r : CraftingManager.REGISTRY) out.add(r);
        return out;
    }

    /** {@code CraftingManager.getInstance().addRecipe(ItemStack, Object...)}; the return value (ShapedRecipes in 1.11) is not available, null. */
    public static ShapedRecipes addRecipeShaped(Object manager, ItemStack output, Object[] params) {
        addShapedRecipe(output, params);
        return null;
    }

    /** {@code CraftingManager.getInstance().addShapelessRecipe(ItemStack, Object...)}; null as the return value. */
    public static ShapelessRecipes addRecipeShapeless(Object manager, ItemStack output, Object[] params) {
        addShapelessRecipe0(output, params);
        return null;
    }

    /** {@code CraftingManager.getInstance().addRecipe(IRecipe)}. */
    public static void addRecipeRecipe(Object manager, IRecipe recipe) {
        addRecipe(recipe);
    }

    // ------------------------------------------------------------------ bridge method helpers (the loader's BridgeMethods call these)

    /** The item of a block (1.11's {@code getSubBlocks(Item, ...)} passed it). */
    public static Object itemOfBlock(Object block) {
        return block instanceof Block b ? Item.getItemFromBlock(b) : null;
    }

    /** The player a 1.11 tooltip is for: the client's own, null where there is no client (a server never asks for tooltips). */
    public static Object clientPlayer() {
        try {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        } catch (Throwable t) {
            return null;
        }
    }

    /** 1.11's "advanced tooltips" flag as 1.12's {@code ITooltipFlag} (a call of a 1.11 tooltip method). */
    public static Object tooltipFlag(boolean advanced) {
        return legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.mcc$of(advanced);
    }

    /** 1.11's {@code CreativeTabs.getTabIconItem()} answered an Item; 1.12 asks for the stack. */
    public static Object stackOf(Object item) {
        return item instanceof Item i ? new ItemStack(i) : ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ super calls of overridden 1.11 hooks

    /** {@code super.getSubItems(item, tab, list)} of a 1.11 item that overrides it: what the item does without the override. */
    public static void superSubItems(Object item, Item ignoredItem, CreativeTabs tab, NonNullList<ItemStack> list) {
        ((Item) item).mcc$defaultSubItems(tab, list);
    }

    /** {@code super.getSubBlocks(item, tab, list)}. */
    public static void superSubBlocks(Object block, Item ignoredItem, CreativeTabs tab, NonNullList<ItemStack> list) {
        ((Block) block).mcc$defaultSubBlocks(tab, list);
    }

    /** {@code super.getDrops(world, pos, state, fortune)} of a 1.11 block that overrides the list form: the block's default drops. */
    public static List<ItemStack> superDrops(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int fortune) {
        return ((Block) block).mcc$defaultDrops(state, fortune);
    }
}
