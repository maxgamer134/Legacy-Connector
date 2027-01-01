package org.kylebeep.legacyconnector.v1_11_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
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

    /** The slave maps of a registry (live, by name), which 1.10's registry callback was handed instead of the registry (loader: BridgeMethods). */
    @SuppressWarnings("rawtypes")
    public static java.util.Map slaveMaps(Object registry) {
        return legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry.mcc$get$slaves((legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry) registry);
    }

    /** {@code IMCMessage.getFunctionValue}: the mod's descriptor has Guava's {@code Optional} and {@code Function}, the shim's has the JDK's. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.google.common.base.Optional imcFunction(Object receiver,
            Class inType, Class outType) {
        java.util.Optional<java.util.function.Function> found = (java.util.Optional) ((legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms.IMCMessage) receiver).getFunctionValue(inType, outType);
        if (found.isEmpty()) return com.google.common.base.Optional.absent();
        java.util.function.Function f = found.get();
        class Wrapper implements com.google.common.base.Function, java.util.function.Function {
            @Override
            public Object apply(Object in) {
                return f.apply(in);
            }
        }
        return com.google.common.base.Optional.of(new Wrapper());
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
        return addVanillaShaped(output, params);
    }

    /** Up to 1.11.2 GameRegistry handed these to CraftingManager, which made the game's class of them: a mod that wants Forge's makes it itself. */
    private static ShapedRecipes addVanillaShaped(ItemStack output, Object[] params) {
        ResourceLocation name = nameFor(output);
        var primer = legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.parseShaped(params);
        ShapedRecipes recipe = new ShapedRecipes("", primer.width, primer.height, primer.input, output);
        recipe.setRegistryName(name);
        addRecipe(recipe);
        return recipe;
    }

    /** {@code GameRegistry.addShapelessRecipe(ItemStack, Object...)}. */
    public static void addShapelessRecipe0(ItemStack output, Object[] params) {
        var items = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.<legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient>create();
        for (Object param : params) {
            var ingredient = legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(param);
            if (ingredient == null) throw new IllegalArgumentException("Invalid shapeless recipe: unknown type " + param.getClass().getName() + "!");
            items.add(ingredient);
        }
        var recipe = new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes("", output, items);
        recipe.setRegistryName(nameFor(output));
        addRecipe(recipe);
    }

    // CraftingManager.getInstance() and the instance methods a mod calls on it. The instance is never used: the methods are static in 1.12.

    /** {@code CraftingManager.getInstance()}: there is no instance in 1.12; the receiver of the redirected calls is ignored. */
    public static CraftingManager craftingManager() {
        return null;
    }

    private static WriteThroughRecipes recipeList;

    /** {@code CraftingManager.getInstance().getRecipeList()}: one list for all, as the old game had. */
    public static synchronized List<IRecipe> getRecipeList(Object manager) {
        if (recipeList == null) recipeList = new WriteThroughRecipes();
        return recipeList;
    }

    /**
     * What {@code getRecipeList()} returns: the recipe registry as a list that writes through. Mods add to it ({@code getRecipeList().add(recipe)}, Botania's
     * recipe helpers read the new recipe back with {@code get(size - 1)}) or remove from it, and the registry follows; a mod that keeps the list sees what
     * is registered later. The game's own recipes stand in front, as vanilla's did: one entry for all of them ({@link ModernRecipes1122}), there from
     * the start, so that a recipe keeps its index and the one added last is the last.
     */
    private static final class WriteThroughRecipes extends org.kylebeep.legacyconnector.core.LiveArrayList<IRecipe> {
        /** The registry's entries this list was brought in line with; the registry makes a new list per change. */
        private List<IRecipe> seen;

        WriteThroughRecipes() {
            rawAdd(0, org.kylebeep.legacyconnector.v1_12_2.bridge.ModernRecipes1122.listed());
        }

        /** Entries keep their places, one registered in place of another takes its place, new ones follow. */
        @Override
        protected void fresh() {
            var registry = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.RECIPES;
            List<IRecipe> now = registry.getValues();
            if (now == seen) return;
            java.util.Set<IRecipe> left = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            left.addAll(now);
            List<IRecipe> next = new ArrayList<>(now.size() + 1);
            for (int i = 0; i < rawSize(); i++) {
                IRecipe r = rawGet(i);
                next.add(left.remove(r) || r instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.ModernRecipes1122 ? r : null);
            }
            for (int i = 0; i < next.size(); i++) {
                IRecipe gone = next.get(i) == null ? rawGet(i) : null;
                IRecipe instead = gone == null || gone.getRegistryName() == null ? null : registry.getValue(gone.getRegistryName());
                if (instead != null && left.remove(instead)) next.set(i, instead);
            }
            next.removeIf(java.util.Objects::isNull);
            for (IRecipe r : now) if (left.contains(r)) next.add(r);
            seen = now;
            if (!same(next)) rawReplace(next);
        }

        private boolean same(List<IRecipe> next) {
            if (next.size() != rawSize()) return false;
            for (int i = 0; i < next.size(); i++) if (next.get(i) != rawGet(i)) return false;
            return true;
        }

        @Override
        public boolean add(IRecipe recipe) {
            fresh(); // what was registered before stands in front of it, also when nobody read the list yet
            addRecipe(recipe);
            fresh();
            return true;
        }

        @Override
        public void add(int index, IRecipe recipe) {
            int before = size();
            addRecipe(recipe);
            fresh();
            if (rawSize() > before && rawGet(rawSize() - 1) == recipe) rawAdd(Math.min(index, before), rawRemove(rawSize() - 1));
        }

        /** {@code set(i, recipe)}: the new recipe replaces the old one under its registry name. */
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public IRecipe set(int index, IRecipe recipe) {
            IRecipe old = get(index);
            // a recipe that is registered already only moves in the list (a mod that sorts or swaps)
            if (recipe == null || recipe == old) return old;
            if (recipe instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.ModernRecipes1122
                    || recipe.getRegistryName() != null && CraftingManager.REGISTRY.getObject(recipe.getRegistryName()) == recipe) return rawSet(index, recipe);
            if (old instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.ModernRecipes1122) {
                addRecipe(recipe); // the game's recipes cannot be replaced: it joins them
                return old;
            }
            if (old != null && old.getRegistryName() != null) {
                IForgeRegistry registry = GameRegistry.findRegistry((Class) IRecipe.class);
                ResourceLocation name = old.getRegistryName();
                // the registry puts the later recipe in the place of the first (indexes a mod kept stay right), the game's own included
                recipe.setRegistryName(name);
                registry.register(recipe);
            } else {
                addRecipe(recipe);
            }
            rawSet(index, recipe);
            return old;
        }

        @Override
        public IRecipe remove(int index) {
            IRecipe r = get(index);
            rawRemove(index);
            var registry = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.RECIPES;
            if (r != null && registry.containsValue(r)) registry.remove(registry.getKey(r));
            return r;
        }

        @Override
        public void sort(java.util.Comparator<? super IRecipe> c) {
            fresh();
            rawSort(c);
        }
    }

    /** {@code CraftingManager.getInstance().addRecipe(ItemStack, Object...)} answered the recipe it made. */
    public static ShapedRecipes addRecipeShaped(Object manager, ItemStack output, Object[] params) {
        return addVanillaShaped(output, params);
    }

    /** {@code CraftingManager.getInstance().addShapelessRecipe(ItemStack, Object...)}, which returned nothing. */
    public static void addRecipeShapeless(Object manager, ItemStack output, Object[] params) {
        addShapelessRecipe0(output, params);
    }

    /** {@code CraftingManager.getInstance().addRecipe(IRecipe)}. */
    public static void addRecipeRecipe(Object manager, IRecipe recipe) {
        addRecipe(recipe);
    }

    // ------------------------------------------------------------------ bridge method helpers (the loader's BridgeMethods call these)

    private static final ThreadLocal<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> PLACING = new ThreadLocal<>();

    /** The stack of the placement in progress on this thread (null: none), set around the block's {@code canPlaceBlockOnSide}. */
    public static void placing(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (stack == null) PLACING.remove();
        else PLACING.set(stack);
    }

    /** The stack 1.10 handed {@code canReplace}: the one being placed, else one of the block's own item (metadata 0); never null. */
    public static Object placedStack(Object block) {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack = PLACING.get();
        if (stack != null) return stack;
        return block instanceof Block b ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(Item.getItemFromBlock(b)) : null;
    }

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

    // ------------------------------------------------------------------ Guava's functional types in Forge's model API (java.util since 1.12)

    /** The java.util form of a Guava optional (the model API of 1.12). */
    public static Object javaOptional(Object guava) {
        return guava instanceof com.google.common.base.Optional<?> o ? java.util.Optional.ofNullable(o.orNull()) : java.util.Optional.empty();
    }

    /** The Guava form of a java.util optional (the model API up to 1.11). */
    public static Object guavaOptional(Object java) {
        return java instanceof java.util.Optional<?> o ? com.google.common.base.Optional.fromNullable(o.orElse(null)) : com.google.common.base.Optional.absent();
    }

    /** A java.util function as a Guava one (the other way needs nothing: Guava's extends java.util's). */
    @SuppressWarnings("unchecked")
    public static Object guavaFunction(Object java) {
        if (java == null || java instanceof com.google.common.base.Function) return java;
        var function = (java.util.function.Function<Object, Object>) java;
        return (com.google.common.base.Function<Object, Object>) function::apply;
    }

    // ------------------------------------------------------------------ super calls of overridden 1.11 hooks

    /** {@code super.getSubItems(item, tab, list)} of a 1.11 item that overrides it: what the item does without the override. */
    public static void superSubItems(Object item, Item ignoredItem, CreativeTabs tab, NonNullList<ItemStack> list) {
        SuperCalls1112.subItems((Item) item, tab, list);
    }

    /**
     * A call of 1.11's {@code renderTileEntityAt(te, x, y, z, partialTicks, destroyStage)} on a tile renderer or the dispatcher: 1.12's
     * {@code render} with the full alpha 1.12's own dispatcher passes (a 1.11 renderer's bridge drops it again).
     */
    public static void renderTileEntityAt(Object renderer, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te, double x, double y, double z,
            float partialTicks, int destroyStage) {
        if (renderer instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<?> tesr) {
            @SuppressWarnings("unchecked")
            var r = (legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity>) tesr;
            r.render(te, x, y, z, partialTicks, destroyStage, 1.0F);
        } else if (renderer instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher d) {
            d.render(te, x, y, z, partialTicks, destroyStage, 1.0F);
        }
    }

    /** {@code super.renderTileEntityAt(...)} of a 1.11 renderer: 1.11's base method drew nothing. */
    public static void superRenderTileEntityAt(Object renderer, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te, double x, double y, double z,
            float partialTicks, int destroyStage) {
    }

    /** A call of 1.11's {@code renderTileEntityFast(te, x, y, z, partialTicks, destroyStage, buffer)}: 1.12's form with full alpha. */
    public static void renderTileEntityFast(Object renderer, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te, double x, double y, double z,
            float partialTicks, int destroyStage, legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer) {
        if (renderer instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<?> tesr) {
            @SuppressWarnings("unchecked")
            var r = (legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity>) tesr;
            r.renderTileEntityFast(te, x, y, z, partialTicks, destroyStage, 1.0F, buffer);
        }
    }

    /** {@code super.renderTileEntityFast(...)} of a 1.11 renderer: the base method drew nothing. */
    public static void superRenderTileEntityFast(Object renderer, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te, double x, double y, double z,
            float partialTicks, int destroyStage, legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder buffer) {
    }

    /** {@code super.getSubBlocks(item, tab, list)}. */
    public static void superSubBlocks(Object block, Item ignoredItem, CreativeTabs tab, NonNullList<ItemStack> list) {
        SuperCalls1112.subBlocks((Block) block, tab, list);
    }

    /** {@code super.getDrops(world, pos, state, fortune)} of a 1.11 block that overrides the list form: the drops of the game's class above it. */
    public static List<ItemStack> superDrops(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int fortune) {
        return SuperCalls1112.drops((Block) block, world, pos, state, fortune);
    }

    /** {@code EnchantmentHelper.getLuckOfSeaModifier(angler)}: 1.12 asks the rod ({@code getFishingLuckBonus}); the better of the two hands, as 1.9 to 1.11.2 did. */
    public static int getLuckOfSeaModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase angler) {
        return Math.max(EnchantmentHelper.getFishingLuckBonus(angler.getHeldItemMainhand()), EnchantmentHelper.getFishingLuckBonus(angler.getHeldItemOffhand()));
    }

    /** {@code EnchantmentHelper.getLureModifier(angler)}: 1.12's {@code getFishingSpeedBonus} of the rod. */
    public static int getLureModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase angler) {
        return Math.max(EnchantmentHelper.getFishingSpeedBonus(angler.getHeldItemMainhand()), EnchantmentHelper.getFishingSpeedBonus(angler.getHeldItemOffhand()));
    }

    /** {@code IBlockState.getMapColor()}: 1.12 added the place, which only a mod's own block reads. */
    public static legacyconnector.v1_12_2.net.minecraft.block.material.MapColor getMapColor(Object state) {
        var s = (legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState) state;
        return s.getBlock().getMapColor(s, null, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN);
    }

    /** {@code EntityPlayer.hasAchievement}: only the server's player knows, the others answered false. */
    public static boolean hasAchievement(Object player, legacyconnector.v1_12_2.net.minecraft.stats.Achievement achievement) {
        if (!(player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp)) return false;
        var stats = mp.getStatFile();
        return stats != null && stats.hasAchievementUnlocked(achievement);
    }
}
