package org.kylebeep.legacyconnector.v1_18_2.jei7;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.ISubtypeManager;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IRecipeLookup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IBookmarkOverlay;
import mezz.jei.api.runtime.IIngredientFilter;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.slf4j.Logger;

/**
 * Methods of JEI 5 to 10 whose name JEI 19 kept with other parameters ({@code forward/1.18.2/lib-calls.tsv}). A translated call of one would otherwise
 * end its plugin's registration phase with NoSuchMethodError or a ClassCastException.
 */
public final class Jei7Api {
    private Jei7Api() {}

    private static final Logger LOG = com.mojang.logging.LogUtils.getLogger();

    // ---- categories --------------------------------------------------------------------------------------------------------------

    /** A category whose constructor failed (JeiCategories1182Pass): the plugin's other categories still register. */
    public static void categoryFailed(Class<?> category, Throwable error) {
        LOG.error("Legacy Connector: recipe category {} of an old recipe viewer plugin could not be made and is left out", category.getName(), error);
    }

    public static void addRecipeCategories(IRecipeCategoryRegistration registration, IRecipeCategory<?>[] categories) {
        registration.addRecipeCategories(Arrays.stream(categories).filter(Objects::nonNull).toArray(IRecipeCategory<?>[]::new));
    }

    // ---- ingredients by value ------------------------------------------------------------------------------------------------------

    /** The ingredient type of a value where only the value is given: an item or a fluid; null for a mod's own type. */
    @SuppressWarnings("unchecked")
    static <V> IIngredientType<V> typeOf(V ingredient) {
        if (ingredient instanceof ItemStack) return (IIngredientType<V>) VanillaTypes.ITEM_STACK;
        if (ingredient instanceof FluidStack) return (IIngredientType<V>) NeoForgeTypes.FLUID_STACK;
        return null;
    }

    public static IDrawable createDrawableIngredient(IGuiHelper helper, Object ingredient) {
        IIngredientType<Object> type = typeOf(ingredient);
        if (type == null) return helper.createBlankDrawable(16, 16);
        return helper.createDrawableIngredient(type, ingredient);
    }

    public static ICraftingGridHelper createCraftingGridHelper(IGuiHelper helper, int firstInputSlot) {
        return new Grid7(helper.createCraftingGridHelper(), firstInputSlot);
    }

    /** {@code ICraftingGridHelper.setInputs(group, inputs)}: the group's slots from the one the helper was made with, laid out by the number of inputs. */
    public static <T> void setInputs(ICraftingGridHelper helper, IGuiIngredientGroup7<T> group, List<List<T>> inputs) {
        int side = inputs.size() > 4 ? 3 : inputs.size() > 1 ? 2 : 1;
        setInputs(helper, group, inputs, side, side);
    }

    public static <T> void setInputs(ICraftingGridHelper helper, IGuiIngredientGroup7<T> group, List<List<T>> inputs, int width, int height) {
        int first = helper instanceof Grid7 grid ? grid.firstInputSlot : 1;
        for (int i = 0; i < inputs.size() && i < 9; i++) group.set(first + gridIndex(i, width, height), inputs.get(i));
    }

    /** JEI 7's place of the i-th input of a width by height recipe in the 3x3 grid. */
    static int gridIndex(int i, int width, int height) {
        if (width == 1) return height > 1 ? i * 3 + 1 : 4;
        if (height == 1) return i + 3;
        if (width == 2) return i > 3 ? i + 2 : i > 1 ? i + 1 : i;
        return height == 2 ? i + 3 : i;
    }

    /** JEI 10: the helper made the slots itself. */
    public static <T> void setInputs(ICraftingGridHelper helper, IRecipeLayoutBuilder builder, IIngredientType<T> type, List<List<T>> inputs, int width, int height) {
        helper.createAndSetInputs(builder, type, inputs, width, height);
    }

    public static <T> void setOutputs(ICraftingGridHelper helper, IRecipeLayoutBuilder builder, IIngredientType<T> type, List<T> outputs) {
        helper.createAndSetOutputs(builder, type, outputs);
    }

    public static boolean isEquivalent(IStackHelper helper, ItemStack first, ItemStack second) {
        return helper.isEquivalent(first, second, UidContext.Ingredient);
    }

    public static String getSubtypeInfo(ISubtypeManager manager, ItemStack stack) {
        return manager.getSubtypeInfo(stack, UidContext.Ingredient);
    }

    public static String getSubtypeInfo(ISubtypeManager manager, FluidStack stack, UidContext context) {
        return manager.getSubtypeInfo(NeoForgeTypes.FLUID_STACK, stack, context);
    }

    @SuppressWarnings("unchecked")
    public static <T> String getSubtypeInfo(ISubtypeManager manager, IIngredientType<T> type, T ingredient, UidContext context) {
        if (ingredient instanceof ItemStack stack) return manager.getSubtypeInfo(stack, context);
        if (type instanceof IIngredientTypeWithSubtypes<?, ?> subtypes) {
            return manager.getSubtypeInfo((IIngredientTypeWithSubtypes<?, T>) subtypes, ingredient, context);
        }
        return "";
    }

    // ---- registration ------------------------------------------------------------------------------------------------------------

    private static RecipeType<?>[] types(ResourceLocation[] uids) {
        List<RecipeType<?>> types = new ArrayList<>();
        for (ResourceLocation uid : uids) {
            RecipeType<?> type = Jei7.type(uid);
            if (type != null) types.add(type);
        }
        return types.toArray(RecipeType<?>[]::new);
    }

    public static <T extends AbstractContainerScreen<?>> void addRecipeClickArea(IGuiHandlerRegistration registration, Class<? extends T> screen, int x, int y,
            int width, int height, ResourceLocation[] uids) {
        RecipeType<?>[] types = types(uids);
        if (types.length > 0) registration.addRecipeClickArea(screen, x, y, width, height, types);
    }

    public static IGuiClickableArea createBasic(int x, int y, int width, int height, ResourceLocation[] uids) {
        return IGuiClickableArea.createBasic(x, y, width, height, types(uids));
    }

    public static void addRecipeCatalyst(IRecipeCatalystRegistration registration, ItemStack catalyst, ResourceLocation[] uids) {
        Jei7.addRecipeCatalyst(registration, catalyst, uids);
    }

    public static <T> void addRecipeCatalyst(IRecipeCatalystRegistration registration, IIngredientType<T> type, T catalyst, ResourceLocation[] uids) {
        RecipeType<?>[] types = types(uids);
        if (types.length > 0) registration.addRecipeCatalyst(type, catalyst, types);
    }

    public static <C extends AbstractContainerMenu, R> void addRecipeTransferHandler(IRecipeTransferRegistration registration, Class<? extends C> menu,
            RecipeType<R> type, int recipeStart, int recipeCount, int inventoryStart, int inventoryCount) {
        registration.addRecipeTransferHandler(menu, (MenuType<C>) null, type, recipeStart, recipeCount, inventoryStart, inventoryCount);
    }

    public static void registerSubtypeInterpreter(ISubtypeRegistration registration, Fluid fluid, IIngredientSubtypeInterpreter<FluidStack> interpreter) {
        registration.registerSubtypeInterpreter(NeoForgeTypes.FLUID_STACK, fluid, interpreter);
    }

    public static void useNbtForSubtypes(ISubtypeRegistration registration, Fluid[] fluids) {
        for (Fluid fluid : fluids) {
            registerSubtypeInterpreter(registration, fluid, (stack, context) -> stack.getComponentsPatch().toString());
        }
    }

    /** {@code hasSubtypeInterpreter}: JEI 19 cannot be asked during registration. */
    public static boolean hasSubtypeInterpreter(ISubtypeRegistration registration, ItemStack stack) {
        return false;
    }

    public static boolean hasSubtypeInterpreter(ISubtypeRegistration registration, FluidStack stack) {
        return false;
    }

    public static Object createAnvilRecipe(IVanillaRecipeFactory factory, ItemStack left, List<ItemStack> right, List<ItemStack> output) {
        return factory.createAnvilRecipe(left, right, output);
    }

    public static Object createAnvilRecipe(IVanillaRecipeFactory factory, List<ItemStack> left, List<ItemStack> right, List<ItemStack> output) {
        return factory.createAnvilRecipe(left, right, output);
    }

    public static IRecipeSlotBuilder setFluidRenderer(IRecipeSlotBuilder slot, int capacity, boolean showCapacity, int width, int height) {
        return slot.setFluidRenderer(capacity, showCapacity, width, height);
    }

    public static void createFocusLink(IRecipeLayoutBuilder builder, IRecipeSlotBuilder[] slots) {
        builder.createFocusLink((IIngredientAcceptor<?>[]) slots);
    }

    public static IRecipeTransferError createUserErrorWithTooltip(IRecipeTransferHandlerHelper helper, String tooltip) {
        return helper.createUserErrorWithTooltip(Component.literal(tooltip));
    }

    /** {@code createUserErrorForSlots(message, slot indices)}: the message alone; the indices were of the old layout's groups. */
    public static IRecipeTransferError createUserErrorForSlots(IRecipeTransferHandlerHelper helper, String tooltip, Collection<?> slots) {
        return createUserErrorWithTooltip(helper, tooltip);
    }

    public static IRecipeTransferError createUserErrorForSlots(IRecipeTransferHandlerHelper helper, Component tooltip, Collection<?> slots) {
        return helper.createUserErrorWithTooltip(tooltip);
    }

    // ---- recipe manager --------------------------------------------------------------------------------------------------------------

    private static IJeiRuntime runtime() {
        try {
            return (IJeiRuntime) Class.forName("mezz.jei.common.Internal").getMethod("getJeiRuntime").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the recipe viewer's runtime is not available", e);
        }
    }

    private static RecipeIngredientRole role(FocusMode7 mode) {
        return mode == FocusMode7.OUTPUT ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
    }

    public static IFocus<?> createFocus(IFocusFactory factory, FocusMode7 mode, Object ingredient) {
        IIngredientType<Object> type = typeOf(ingredient);
        if (type == null) type = runtime().getIngredientManager().getIngredientType(ingredient);
        return factory.createFocus(role(mode), type, ingredient);
    }

    public static IFocus<?> createFocus(IRecipeManager manager, FocusMode7 mode, Object ingredient) {
        return createFocus(runtime().getJeiHelpers().getFocusFactory(), mode, ingredient);
    }

    @SuppressWarnings("unchecked")
    public static IRecipeCategory<?> getRecipeCategory(IRecipeManager manager, ResourceLocation uid) {
        RecipeType<Object> type = (RecipeType<Object>) Jei7.type(uid);
        return type == null ? null : manager.createRecipeCategoryLookup().limitTypes(List.of(type)).includeHidden().get().findFirst().orElse(null);
    }

    public static IRecipeCategory<?> getRecipeCategory(IRecipeManager manager, ResourceLocation uid, boolean onlyVisible) {
        return getRecipeCategory(manager, uid);
    }

    public static <T> IRecipeLayoutDrawable<T> createRecipeLayoutDrawable(IRecipeManager manager, IRecipeCategory<T> category, T recipe, IFocus<?> focus) {
        IFocusFactory factory = runtime().getJeiHelpers().getFocusFactory();
        return manager.createRecipeLayoutDrawable(category, recipe, focus == null ? factory.getEmptyFocusGroup() : factory.createFocusGroup(List.of(focus)))
                .orElse(null);
    }

    public static void hideRecipeCategory(IRecipeManager manager, ResourceLocation uid) {
        RecipeType<?> type = Jei7.type(uid);
        if (type != null) manager.hideRecipeCategory(type);
    }

    public static void unhideRecipeCategory(IRecipeManager manager, ResourceLocation uid) {
        RecipeType<?> type = Jei7.type(uid);
        if (type != null) manager.unhideRecipeCategory(type);
    }

    public static List<IRecipeCategory<?>> getRecipeCategories(IRecipeManager manager) {
        return manager.createRecipeCategoryLookup().get().collect(java.util.stream.Collectors.toList());
    }

    public static List<IRecipeCategory<?>> getRecipeCategories(IRecipeManager manager, List<ResourceLocation> uids) {
        List<IRecipeCategory<?>> categories = new ArrayList<>();
        for (ResourceLocation uid : uids) {
            IRecipeCategory<?> category = getRecipeCategory(manager, uid);
            if (category != null) categories.add(category);
        }
        return categories;
    }

    public static List<IRecipeCategory<?>> getRecipeCategories(IRecipeManager manager, IFocus<?> focus, boolean includeHidden) {
        var lookup = manager.createRecipeCategoryLookup();
        if (focus != null) lookup = lookup.limitFocus(List.of(focus));
        if (includeHidden) lookup = lookup.includeHidden();
        return lookup.get().collect(ImmutableList.toImmutableList());
    }

    public static List<IRecipeCategory<?>> getRecipeCategories(IRecipeManager manager, Collection<ResourceLocation> uids, IFocus<?> focus,
            boolean includeHidden) {
        return getRecipeCategories(manager, focus, includeHidden).stream().filter(c -> uids.contains(c.getRecipeType().getUid()))
                .collect(ImmutableList.toImmutableList());
    }

    private static <T> List<T> recipes(IRecipeManager manager, IRecipeCategory<T> category, IFocus<?> focus, boolean includeHidden) {
        IRecipeLookup<T> lookup = manager.createRecipeLookup(category.getRecipeType());
        if (focus != null) lookup = lookup.limitFocus(List.of(focus));
        if (includeHidden) lookup = lookup.includeHidden();
        return lookup.get().collect(java.util.stream.Collectors.toList());
    }

    public static <T> List<T> getRecipes(IRecipeManager manager, IRecipeCategory<T> category) {
        return recipes(manager, category, null, false);
    }

    public static <T> List<T> getRecipes(IRecipeManager manager, IRecipeCategory<T> category, IFocus<?> focus) {
        return recipes(manager, category, focus, false);
    }

    public static <T> List<T> getRecipes(IRecipeManager manager, IRecipeCategory<T> category, IFocus<?> focus, boolean includeHidden) {
        return ImmutableList.copyOf(recipes(manager, category, focus, includeHidden));
    }

    public static List<Object> getRecipeCatalysts(IRecipeManager manager, IRecipeCategory<?> category, boolean includeHidden) {
        var lookup = manager.createRecipeCatalystLookup(category.getRecipeType());
        if (includeHidden) lookup = lookup.includeHidden();
        return lookup.get().map(t -> (Object) t.getIngredient()).collect(ImmutableList.toImmutableList());
    }

    public static List<Object> getRecipeCatalysts(IRecipeManager manager, IRecipeCategory<?> category) {
        return getRecipeCatalysts(manager, category, false);
    }

    @SuppressWarnings("unchecked")
    public static void unhideRecipe(IRecipeManager manager, Object recipe, ResourceLocation uid) {
        RecipeType<Object> type = (RecipeType<Object>) Jei7.type(uid);
        if (type != null && type.getRecipeClass().isInstance(recipe)) manager.unhideRecipes(type, List.of(recipe));
    }

    @SuppressWarnings("unchecked")
    public static void addRecipe(IRecipeManager manager, Object recipe, ResourceLocation uid) {
        RecipeType<Object> type = (RecipeType<Object>) Jei7.type(uid);
        if (type != null && type.getRecipeClass().isInstance(recipe)) manager.addRecipes(type, List.of(recipe));
    }

    // ---- runtime ------------------------------------------------------------------------------------------------------------------------

    public static void showCategories(IRecipesGui gui, List<ResourceLocation> uids) {
        List<RecipeType<?>> types = new ArrayList<>();
        for (ResourceLocation uid : uids) {
            RecipeType<?> type = Jei7.type(uid);
            if (type != null) types.add(type);
        }
        if (!types.isEmpty()) gui.showTypes(types);
    }

    public static <T> T getIngredientUnderMouse(IRecipesGui gui, IIngredientType<T> type) {
        return gui.getIngredientUnderMouse(type).orElse(null);
    }

    public static Object getIngredientUnderMouse(IBookmarkOverlay overlay) {
        return overlay.getIngredientUnderMouse().map(t -> (Object) t.getIngredient()).orElse(null);
    }

    public static Object getIngredientUnderMouse(IIngredientListOverlay overlay) {
        return overlay.getIngredientUnderMouse().map(t -> (Object) t.getIngredient()).orElse(null);
    }

    public static ImmutableList<ItemStack> getVisibleIngredients(IIngredientListOverlay overlay) {
        return ImmutableList.copyOf(overlay.getVisibleIngredients(VanillaTypes.ITEM_STACK));
    }

    public static ImmutableList<ItemStack> getFilteredIngredients(IIngredientFilter filter) {
        return ImmutableList.copyOf(filter.getFilteredIngredients(VanillaTypes.ITEM_STACK));
    }

    public static IIngredientType<?> getIngredientType(IIngredientManager manager, Class<?> ingredientClass) {
        return manager.getIngredientTypeChecked(ingredientClass).orElse(null);
    }

    public static void drawRecipe(IRecipeLayoutDrawable<?> layout, PoseStack pose, int mouseX, int mouseY) {
        layout.drawRecipe(Gui1192.graphics(pose), mouseX, mouseY);
    }

    public static void drawOverlays(IRecipeLayoutDrawable<?> layout, PoseStack pose, int mouseX, int mouseY) {
        layout.drawOverlays(Gui1192.graphics(pose), mouseX, mouseY);
    }

    public static Object getIngredientUnderMouse(IRecipeLayoutDrawable<?> layout, int mouseX, int mouseY) {
        ItemStack item = getItemStackUnderMouse(layout, mouseX, mouseY);
        return item != null ? item : layout.getIngredientUnderMouse(mouseX, mouseY, NeoForgeTypes.FLUID_STACK).orElse(null);
    }

    public static <T> T getIngredientUnderMouse(IRecipeLayoutDrawable<?> layout, int mouseX, int mouseY, IIngredientType<T> type) {
        return layout.getIngredientUnderMouse(mouseX, mouseY, type).orElse(null);
    }

    public static ItemStack getItemStackUnderMouse(IRecipeLayoutDrawable<?> layout, int mouseX, int mouseY) {
        return layout.getItemStackUnderMouse(mouseX, mouseY).orElse(null);
    }

    /** JEI 7's helper, which only remembers where the group's input slots start. */
    static final class Grid7 implements ICraftingGridHelper {
        private final ICraftingGridHelper grid;
        final int firstInputSlot;

        Grid7(ICraftingGridHelper grid, int firstInputSlot) {
            this.grid = grid;
            this.firstInputSlot = firstInputSlot;
        }

        @Override
        public List<IRecipeSlotBuilder> createAndSetNamedIngredients(IRecipeLayoutBuilder builder, List<Pair<String, net.minecraft.world.item.crafting.Ingredient>> inputs,
                int width, int height) {
            return grid.createAndSetNamedIngredients(builder, inputs, width, height);
        }

        @Override
        public void createAndSetIngredients(IRecipeLayoutBuilder builder, List<net.minecraft.world.item.crafting.Ingredient> inputs, int width, int height) {
            grid.createAndSetIngredients(builder, inputs, width, height);
        }

        @Override
        public <T> List<IRecipeSlotBuilder> createAndSetNamedInputs(IRecipeLayoutBuilder builder, IIngredientType<T> type, List<Pair<String, List<T>>> inputs,
                int width, int height) {
            return grid.createAndSetNamedInputs(builder, type, inputs, width, height);
        }

        @Override
        public <T> List<IRecipeSlotBuilder> createAndSetInputs(IRecipeLayoutBuilder builder, IIngredientType<T> type, List<List<T>> inputs, int width, int height) {
            return grid.createAndSetInputs(builder, type, inputs, width, height);
        }

        @Override
        public <T> void setInputs(List<IRecipeSlotBuilder> slots, IIngredientType<T> type, List<List<T>> inputs, int width, int height) {
            grid.setInputs(slots, type, inputs, width, height);
        }

        /** The slot of ingredient {@code i} in the 3 by 3 grid. JEI 19.70 asks for it, earlier ones have no such method (so no override): worked out here as JEI does. */
        public int getCraftingIndex(int i, int width, int height) {
            if (width == 1) return height == 1 ? 4 : i * 3 + 1;
            if (height == 1) return i + 3;
            if (width == 2) return i + (i > 3 ? 2 : i > 1 ? 1 : 0);
            return height == 2 ? i + 3 : i;
        }

        @Override
        public <T> IRecipeSlotBuilder createAndSetOutputs(IRecipeLayoutBuilder builder, IIngredientType<T> type, List<T> outputs) {
            return grid.createAndSetOutputs(builder, type, outputs);
        }
    }
}
