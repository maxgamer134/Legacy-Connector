package org.kylebeep.legacyconnector.v1_18_2.jei7;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** Records the slots an old {@code setRecipe} lays out, then builds them for JEI 19. An item slot's position is its 18x18 box: the item is one in. */
final class Layout7 implements IRecipeLayout7 {
    private final IRecipeCategory<?> category;
    private final IFocusGroup focuses;
    private final Map<IIngredientType<?>, Group<?>> groups = new LinkedHashMap<>();
    private final Items items = new Items();
    private final Fluids fluids = new Fluids();
    private int[] transferButton;
    private boolean shapeless;

    Layout7(IRecipeCategory<?> category, IFocusGroup focuses) {
        this.category = category;
        this.focuses = focuses;
        groups.put(VanillaTypes.ITEM_STACK, items);
        groups.put(NeoForgeTypes.FLUID_STACK, fluids);
    }

    @Override
    public IGuiItemStackGroup7 getItemStacks() {
        return items;
    }

    @Override
    public IGuiFluidStackGroup7 getFluidStacks() {
        return fluids;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> IGuiIngredientGroup7<T> getIngredientsGroup(IIngredientType<T> type) {
        return (IGuiIngredientGroup7<T>) groups.computeIfAbsent(type, Group::new);
    }

    @Override
    public IFocus<?> getFocus() {
        return focuses == null ? null : focuses.getAllFocuses().stream().findFirst().orElse(null);
    }

    @Override
    public <V> IFocus<V> getFocus(IIngredientType<V> type) {
        return focuses == null ? null : focuses.getFocuses(type).findFirst().orElse(null);
    }

    @Override
    public IRecipeCategory<?> getRecipeCategory() {
        return category;
    }

    @Override
    public void moveRecipeTransferButton(int x, int y) {
        transferButton = new int[] {x, y};
    }

    @Override
    public void setShapeless() {
        shapeless = true;
    }

    void build(IRecipeLayoutBuilder builder) {
        for (Group<?> group : groups.values()) group.build(builder);
        if (transferButton != null) builder.moveRecipeTransferButton(transferButton[0], transferButton[1]);
        if (shapeless) builder.setShapeless();
    }

    /** The slots JEI shows now, as the old layout: for an old recipe transfer handler. */
    static Layout7 of(IRecipeCategory<?> category, List<IRecipeSlotView> views) {
        Layout7 layout = new Layout7(category, null);
        int index = 0;
        for (IRecipeSlotView view : views) {
            boolean input = view.getRole() == RecipeIngredientRole.INPUT;
            if (!input && view.getRole() != RecipeIngredientRole.OUTPUT) continue;
            List<ItemStack> stacks = view.getItemStacks().toList();
            if (!stacks.isEmpty() || view.getAllIngredients().findAny().isEmpty()) {
                layout.items.init(index, input, 0, 0);
                layout.items.set(index, new ArrayList<>(stacks));
            } else {
                List<FluidStack> fluid = view.getIngredients(NeoForgeTypes.FLUID_STACK).toList();
                layout.fluids.init(index, input, 0, 0);
                layout.fluids.set(index, new ArrayList<>(fluid));
            }
            index++;
        }
        return layout;
    }

    static final class Slot<T> implements IGuiIngredient7<T> {
        boolean input, initialised, overlayFluid;
        int x, y, width = 16, height = 16, capacity;
        boolean showCapacity;
        IDrawable overlay, background;
        IIngredientRenderer<T> renderer;
        List<T> ingredients = new ArrayList<>();

        @Override
        public T getDisplayedIngredient() {
            return ingredients.isEmpty() ? null : ingredients.get((int) (System.currentTimeMillis() / 1000 % ingredients.size()));
        }

        @Override
        public List<T> getAllIngredients() {
            return ingredients;
        }

        @Override
        public boolean isInput() {
            return input;
        }

        @Override
        public void drawHighlight(PoseStack pose, int color, int xOffset, int yOffset) {
            var graphics = org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.graphics(pose);
            graphics.fill(x + 1 + xOffset, y + 1 + yOffset, x + 17 + xOffset, y + 17 + yOffset, color);
        }
    }

    static class Group<T> implements IGuiIngredientGroup7<T> {
        private final IIngredientType<T> type;
        final Map<Integer, Slot<T>> slots = new TreeMap<>();
        private final List<ITooltipCallback7<T>> callbacks = new ArrayList<>();

        Group(IIngredientType<T> type) {
            this.type = type;
        }

        Slot<T> slot(int index) {
            return slots.computeIfAbsent(index, i -> new Slot<>());
        }

        @Override
        public void set(IIngredients7 ingredients) {
            List<List<T>> inputs = ingredients.getInputs(type), outputs = ingredients.getOutputs(type);
            int in = 0, out = 0;
            for (Slot<T> slot : slots.values()) {
                if (slot.input && in < inputs.size()) slot.ingredients = new ArrayList<>(inputs.get(in++));
                else if (!slot.input && out < outputs.size()) slot.ingredients = new ArrayList<>(outputs.get(out++));
            }
        }

        @Override
        public void set(int index, List<T> list) {
            slot(index).ingredients = list == null ? new ArrayList<>() : new ArrayList<>(list);
        }

        @Override
        public void set(int index, T ingredient) {
            List<T> list = new ArrayList<>();
            if (ingredient != null) list.add(ingredient);
            slot(index).ingredients = list;
        }

        @Override
        public void setBackground(int index, IDrawable background) {
            slot(index).background = background;
        }

        @Override
        public void addTooltipCallback(ITooltipCallback7<T> callback) {
            callbacks.add(callback);
        }

        @Override
        public Map<Integer, ? extends IGuiIngredient7<T>> getGuiIngredients() {
            return slots;
        }

        @Override
        public void init(int index, boolean input, int x, int y) {
            Slot<T> slot = slot(index);
            slot.initialised = true;
            slot.input = input;
            slot.x = x;
            slot.y = y;
        }

        @Override
        public void init(int index, boolean input, IIngredientRenderer<T> renderer, int x, int y, int width, int height, int xPadding, int yPadding) {
            init(index, input, x + xPadding - 1, y + yPadding - 1);
            Slot<T> slot = slot(index);
            slot.renderer = renderer;
            slot.width = width - 2 * xPadding;
            slot.height = height - 2 * yPadding;
        }

        @Override
        public void setOverrideDisplayFocus(IFocus<T> focus) {
            // JEI 19 narrows the slots to the looked-up ingredient itself
        }

        void build(IRecipeLayoutBuilder builder) {
            slots.forEach((index, slot) -> {
                if (!slot.initialised) return; // set but never placed: JEI 7 drew nothing for it
                boolean fluid = slot.capacity > 0;
                IRecipeSlotBuilder built = builder.addSlot(slot.input ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT,
                        fluid ? slot.x : slot.x + 1, fluid ? slot.y : slot.y + 1);
                if (fluid) {
                    built.setFluidRenderer(slot.capacity, slot.showCapacity, slot.width, slot.height);
                    if (slot.overlay != null) built.setOverlay(slot.overlay, 0, 0);
                } else if (slot.renderer != null) {
                    built.setCustomRenderer(type, new Sized<>(slot.renderer, slot.width, slot.height));
                }
                if (slot.background != null) built.setBackground(slot.background, fluid ? 0 : -1, fluid ? 0 : -1);
                built.addIngredients(type, slot.ingredients);
                for (ITooltipCallback7<T> callback : callbacks) {
                    built.addTooltipCallback((view, tooltip) ->
                            callback.onTooltip(index, slot.input, view.getDisplayedIngredient(type).orElse(null), tooltip));
                }
            });
        }
    }

    static final class Items extends Group<ItemStack> implements IGuiItemStackGroup7 {
        Items() {
            super(VanillaTypes.ITEM_STACK);
        }

        @Override
        public void init(int index, boolean input, int x, int y) {
            super.init(index, input, x, y);
        }

        @Override
        public void set(int index, ItemStack stack) {
            super.set(index, stack);
        }
    }

    static final class Fluids extends Group<FluidStack> implements IGuiFluidStackGroup7 {
        Fluids() {
            super(NeoForgeTypes.FLUID_STACK);
        }

        @Override
        public void init(int index, boolean input, int x, int y, int width, int height, int capacityMb, boolean showCapacity, IDrawable overlay) {
            init(index, input, x, y);
            Slot<FluidStack> slot = slot(index);
            slot.width = width;
            slot.height = height;
            slot.capacity = Math.max(1, capacityMb);
            slot.showCapacity = showCapacity;
            slot.overlay = overlay;
        }

        @Override
        public void set(int index, FluidStack stack) {
            super.set(index, stack);
        }
    }

    /** A mod's ingredient renderer in a slot of a size of its own. */
    private record Sized<T>(IIngredientRenderer<T> renderer, int width, int height) implements IIngredientRenderer<T> {
        @Override
        public void render(net.minecraft.client.gui.GuiGraphics graphics, T ingredient) {
            renderer.render(graphics, ingredient);
        }

        @Override
        @SuppressWarnings("removal")
        public List<net.minecraft.network.chat.Component> getTooltip(T ingredient, net.minecraft.world.item.TooltipFlag flag) {
            return renderer.getTooltip(ingredient, flag);
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }
    }
}
