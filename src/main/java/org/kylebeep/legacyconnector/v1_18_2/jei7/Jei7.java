package org.kylebeep.legacyconnector.v1_18_2.jei7;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.slf4j.Logger;

/** Calls of JEI 5 to 9 that JEI 19 has no method or field for ({@code forward/1.18.2/lib-calls.tsv}): recipes, catalysts and transfers by category id. */
public final class Jei7 {
    private Jei7() {}

    private static final Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Map<ResourceLocation, RecipeType<?>> TYPES = new ConcurrentHashMap<>();

    static RecipeType<?> register(ResourceLocation uid, Class<?> recipeClass) {
        RecipeType<?> known = TYPES.get(uid);
        if (known != null && known.getRecipeClass() == recipeClass) return known;
        RecipeType<?> type = new RecipeType<>(uid, recipeClass);
        TYPES.put(uid, type);
        return type;
    }

    /** The type of a category id: a translated mod's own, or the viewer's category of the vanilla id; null when there is none. */
    static RecipeType<?> type(ResourceLocation uid) {
        RecipeType<?> type = TYPES.get(uid);
        if (type != null || !uid.getNamespace().equals("minecraft")) return type;
        return switch (uid.getPath()) {
            case "crafting" -> RecipeTypes.CRAFTING;
            case "furnace" -> RecipeTypes.SMELTING;
            case "smoking" -> RecipeTypes.SMOKING;
            case "blasting" -> RecipeTypes.BLASTING;
            case "stonecutting" -> RecipeTypes.STONECUTTING;
            case "campfire" -> RecipeTypes.CAMPFIRE_COOKING;
            case "fuel" -> RecipeTypes.FUELING;
            case "brewing" -> RecipeTypes.BREWING;
            case "anvil" -> RecipeTypes.ANVIL;
            case "smithing" -> RecipeTypes.SMITHING;
            default -> null;
        };
    }

    private static RecipeType<?>[] types(ResourceLocation[] uids) {
        List<RecipeType<?>> types = new ArrayList<>();
        for (ResourceLocation uid : uids) {
            RecipeType<?> type = type(uid);
            if (type != null) types.add(type);
            else LOG.warn("Legacy Connector: no recipe category {} for a catalyst of an old recipe viewer plugin", uid);
        }
        return types.toArray(RecipeType<?>[]::new);
    }

    @SuppressWarnings("unchecked")
    public static void addRecipes(IRecipeRegistration registration, Collection<?> recipes, ResourceLocation uid) {
        RecipeType<Object> type = (RecipeType<Object>) type(uid);
        if (type == null) {
            LOG.warn("Legacy Connector: {} recipes of an old recipe viewer plugin name the category {}, which is not registered", recipes.size(), uid);
            return;
        }
        List<Object> list = new ArrayList<>();
        int made = 0;
        for (Object recipe : recipes) {
            // the viewer's own categories of vanilla recipes hold them with their ids
            if (type.getRecipeClass() == RecipeHolder.class && recipe instanceof Recipe<?> bare) {
                recipe = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "jei7/" + uid.getPath() + "/" + made++), bare);
            }
            if (type.getRecipeClass().isInstance(recipe)) list.add(recipe);
        }
        registration.addRecipes(type, list);
    }

    public static void addRecipeCatalyst(IRecipeCatalystRegistration registration, Object catalyst, ResourceLocation[] uids) {
        RecipeType<?>[] types = types(uids);
        if (types.length == 0) return;
        if (catalyst instanceof ItemStack stack) {
            registration.addRecipeCatalyst(stack, types);
        } else {
            typedCatalyst(registration, catalyst, types);
        }
    }

    private static <T> void typedCatalyst(IRecipeCatalystRegistration registration, T catalyst, RecipeType<?>[] types) {
        registration.getIngredientManager().getIngredientTypeChecked(catalyst)
                .ifPresent(type -> registration.addRecipeCatalyst(type, catalyst, types));
    }

    public static <T> void addIngredientInfo(IRecipeRegistration registration, T ingredient, IIngredientType<T> type, String[] keys) {
        registration.addIngredientInfo(ingredient, type, translated(keys));
    }

    public static <T> void addIngredientInfo(IRecipeRegistration registration, List<T> ingredients, IIngredientType<T> type, String[] keys) {
        registration.addIngredientInfo(ingredients, type, translated(keys));
    }

    private static Component[] translated(String[] keys) {
        Component[] components = new Component[keys.length];
        for (int i = 0; i < keys.length; i++) components[i] = Component.translatable(keys[i]);
        return components;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addRecipeTransferHandler(IRecipeTransferRegistration registration, Class<?> menu, ResourceLocation uid, int recipeStart,
            int recipeCount, int inventoryStart, int inventoryCount) {
        RecipeType type = type(uid);
        if (type != null) registration.addRecipeTransferHandler((Class) menu, (MenuType) null, type, recipeStart, recipeCount, inventoryStart, inventoryCount);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addRecipeTransferHandler(IRecipeTransferRegistration registration, IRecipeTransferHandler<?, ?> handler, ResourceLocation uid) {
        RecipeType type = type(uid);
        if (type == null) return;
        if (!(handler instanceof Jei7TransferHandler old)) {
            registration.addRecipeTransferHandler((IRecipeTransferHandler) handler, type);
            return;
        }
        registration.addRecipeTransferHandler(new IRecipeTransferHandler<AbstractContainerMenu, Object>() {
            @Override
            public Class<? extends AbstractContainerMenu> getContainerClass() {
                return (Class) handler.getContainerClass();
            }

            @Override
            public Optional<MenuType<AbstractContainerMenu>> getMenuType() {
                return Optional.empty();
            }

            @Override
            public RecipeType<Object> getRecipeType() {
                return type;
            }

            @Override
            public IRecipeTransferError transferRecipe(AbstractContainerMenu menu, Object recipe, IRecipeSlotsView slots, Player player, boolean max,
                    boolean transfer) {
                return old.transferRecipe(menu, recipe, Layout7.of(null, slots.getSlotViews()), player, max, transfer);
            }
        }, type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addUniversalRecipeTransferHandler(IRecipeTransferRegistration registration, IRecipeTransferHandler<?, ?> handler) {
        if (!(handler instanceof Jei7TransferHandler old)) {
            registration.addUniversalRecipeTransferHandler((IRecipeTransferHandler) handler);
            return;
        }
        registration.addUniversalRecipeTransferHandler(new IUniversalRecipeTransferHandler<AbstractContainerMenu>() {
            @Override
            public Class<? extends AbstractContainerMenu> getContainerClass() {
                return (Class) handler.getContainerClass();
            }

            @Override
            public Optional<MenuType<AbstractContainerMenu>> getMenuType() {
                return Optional.empty();
            }

            @Override
            public IRecipeTransferError transferRecipe(AbstractContainerMenu menu, Object recipe, IRecipeSlotsView slots, Player player, boolean max,
                    boolean transfer) {
                return old.transferRecipe(menu, recipe, Layout7.of(null, slots.getSlotViews()), player, max, transfer);
            }
        });
    }

    /** {@code registerSubtypeInterpreter(Item, ISubtypeInterpreter)}; one that fails on a stack (its tag is gone) names no subtype. */
    public static void registerSubtypeInterpreter(ISubtypeRegistration registration, Item item, SubtypeInterpreter7 interpreter) {
        registration.registerSubtypeInterpreter(item, (IIngredientSubtypeInterpreter<ItemStack>) (stack, context) -> {
            try {
                String subtype = interpreter.apply(stack, context);
                return subtype == null ? SubtypeInterpreter7.NONE : subtype;
            } catch (RuntimeException e) {
                return SubtypeInterpreter7.NONE;
            }
        });
    }

    /** {@code IRecipeManager.hideRecipe(recipe, categoryUid)}. */
    @SuppressWarnings("unchecked")
    public static void hideRecipe(IRecipeManager manager, Object recipe, ResourceLocation uid) {
        RecipeType<Object> type = (RecipeType<Object>) type(uid);
        if (type != null && type.getRecipeClass().isInstance(recipe)) manager.hideRecipes(type, List.of(recipe));
    }

    /** {@code IRecipesGui.getIngredientUnderMouse()}: an item or a fluid stack, or null. */
    public static Object getIngredientUnderMouse(IRecipesGui gui) {
        Optional<?> item = gui.getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
        return item.isPresent() ? item.get() : gui.getIngredientUnderMouse(NeoForgeTypes.FLUID_STACK).orElse(null);
    }

    /** {@code VanillaTypes.ITEM}. */
    public static IIngredientType<ItemStack> itemType() {
        return VanillaTypes.ITEM_STACK;
    }

    /** {@code VanillaTypes.FLUID}. */
    public static IIngredientType<net.neoforged.neoforge.fluids.FluidStack> fluidType() {
        return NeoForgeTypes.FLUID_STACK;
    }

    public static <V> V getValue(IFocus<V> focus) {
        return focus.getTypedValue().getIngredient();
    }

    public static FocusMode7 getMode(IFocus<?> focus) {
        return focus.getRole() == RecipeIngredientRole.OUTPUT ? FocusMode7.OUTPUT : FocusMode7.INPUT;
    }

    /** Bridge result: a category's title was a translated string. */
    public static Component title(String title) {
        return Component.literal(String.valueOf(title));
    }

    /** Bridge result: JEI 5 to 7 (1.14 to 1.16) gave a category's tooltip as translated strings. */
    public static java.util.List<Component> lines(java.util.List<?> lines) {
        if (lines == null) return java.util.List.of();
        java.util.List<Component> out = new java.util.ArrayList<>(lines.size());
        for (Object line : lines) out.add(line instanceof Component c ? c : Component.literal(String.valueOf(line)));
        return out;
    }

    /** Bridge argument: {@code handleClick(.., int mouseButton)} is {@code handleInput(.., InputConstants.Key)}; -1 for a keyboard key. */
    public static int button(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.MOUSE ? key.getValue() : -1;
    }

    /** Bridge argument: an old ingredient renderer drew at a position; JEI 19 translates the graphics there itself. */
    public static int zero(net.minecraft.client.gui.GuiGraphics graphics) {
        return 0;
    }
}
