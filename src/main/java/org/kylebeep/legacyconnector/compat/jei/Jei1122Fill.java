package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Basic;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Entry;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Handler;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Info;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;

/**
 * {@link Jei1122Transfer} on the modern JEI: a basic registration (slot ranges) and a legacy {@code IRecipeTransferInfo} are handed to its own
 * basic transfer; a plugin's own {@code IRecipeTransferHandler} runs against a legacy recipe layout rebuilt from the shown recipe.
 */
final class Jei1122Fill {
    private static final org.slf4j.Logger LOG = Jei1122Host.LOG;

    private Jei1122Fill() {}

    /** The modern error for a legacy one (what the modern JEI shows on the plus button). */
    static mezz.jei.api.recipe.transfer.IRecipeTransferError modern(mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper helper, IRecipeTransferError legacy,
            Recipe recipe, IRecipeSlotsView shown) {
        if (legacy == null) return null;
        if (legacy.getType() == IRecipeTransferError.Type.INTERNAL) return helper.createInternalError();
        var message = Component.literal(Jei1122Transfer.message(legacy));
        var missing = legacy instanceof Jei1122Transfer.Error e && !e.slots().isEmpty() ? slots(recipe, e.slots(), shown) : List.<IRecipeSlotView>of();
        return missing.isEmpty() ? helper.createUserErrorWithTooltip(message) : helper.createUserErrorForMissingSlots(message, missing);
    }

    /** The slots JEI shows for a page's item slots of these numbers: it has them in the order of the page, and its crafting page the result last. */
    static List<IRecipeSlotView> slots(Recipe recipe, java.util.Collection<Integer> numbers, IRecipeSlotsView shown) {
        List<IRecipeSlotView> out = new ArrayList<>();
        if (VanillaPages.ALL.contains(recipe.category().uid)) {
            if (!recipe.category().uid.equals(VanillaRecipeCategoryUid.CRAFTING)) return out;
            var grid = shown.getSlotViews(RecipeIngredientRole.INPUT);
            for (int n : numbers) if (n > 0 && n <= grid.size()) out.add(grid.get(n - 1));
            return out;
        }
        var views = shown.getSlotViews();
        int at = 0;
        for (var p : recipe.category().layoutOf(recipe).placed()) {
            if (p.kind == Jei1122Host.Kind.OWN) continue;
            if (at >= views.size()) break;
            var view = views.get(at++);
            if (p.kind == Jei1122Host.Kind.ITEM && numbers.contains(p.index()) && p.input == (view.getRole() == RecipeIngredientRole.INPUT)) out.add(view);
        }
        return out;
    }

    static void register(IRecipeTransferRegistration registration, Jei1122Bridge bridge) {
        for (var page : bridge.categories) {
            // a category no plugin fills keeps no button
            if (bridge.transfers().stream().anyMatch(e -> e.uid().equals(page.uid) || e.uid().equals(Jei1122Transfer.UNIVERSAL))) {
                add(registration, bridge, ((Jei1122Bridge.Category) page).type, page.uid, (recipe, shown) -> recipe);
            }
        }
        for (String uid : VanillaPages.BEFORE_MODS) {
            RecipeType<?> type = bridge.typeOf(uid);
            if (type != null) add(registration, bridge, type, uid, (recipe, shown) -> legacyOf(bridge, uid, recipe, shown));
        }
    }

    private static <R> void add(IRecipeTransferRegistration registration, Jei1122Bridge bridge, RecipeType<R> type, String uid, BiFunction<R, IRecipeSlotsView, Recipe> legacy) {
        try {
            registration.addRecipeTransferHandler(new Dispatcher<>(registration.getTransferHelper(), bridge, type, uid, legacy), type);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused the 1.12.2 transfer handler of {}: {}", uid, e.toString());
        }
    }

    /** A recipe of JEI's own as the plugin gave it, or made from what it shows. */
    private static Recipe legacyOf(Jei1122Bridge bridge, String uid, Object recipe, IRecipeSlotsView shown) {
        if (Jei1122Bridge.WRAPPERS.get(recipe) instanceof IRecipeWrapper own) return new Recipe(own, bridge.vanilla.page(uid));
        var parts = Jei1122OnJei.partsOf(recipe);
        if (parts == null) return null;
        List<List<Object>> in = parts.in();
        if (uid.equals(VanillaRecipeCategoryUid.CRAFTING)) {
            in = new ArrayList<>();
            for (var slot : shown.getSlotViews(RecipeIngredientRole.INPUT)) in.add(new ArrayList<>(slot.getItemStacks().toList()));
        }
        return bridge.vanilla.recipeOf(uid, in, parts.made());
    }

    /** One modern handler per category: the legacy registration for the open container does the work. */
    private static final class Dispatcher<R> implements mezz.jei.api.recipe.transfer.IRecipeTransferHandler<LegacyMenu1122, R> {
        private final mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper helper;
        private final Jei1122Bridge bridge;
        private final RecipeType<R> type;
        private final String uid;
        private final BiFunction<R, IRecipeSlotsView, Recipe> legacy;

        Dispatcher(mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper helper, Jei1122Bridge bridge, RecipeType<R> type, String uid,
                BiFunction<R, IRecipeSlotsView, Recipe> legacy) {
            this.helper = helper;
            this.bridge = bridge;
            this.type = type;
            this.uid = uid;
            this.legacy = legacy;
        }

        @Override
        public Class<? extends LegacyMenu1122> getContainerClass() {
            return LegacyMenu1122.class;
        }

        @Override
        public Optional<MenuType<LegacyMenu1122>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return type;
        }

        @Override
        public mezz.jei.api.recipe.transfer.IRecipeTransferError transferRecipe(LegacyMenu1122 menu, R recipe, IRecipeSlotsView slots, Player player,
                boolean maxTransfer, boolean doTransfer) {
            try {
                Entry e = Jei1122Transfer.find(bridge.transfers(), menu.legacy(), uid);
                if (e == null) return helper.createInternalError();
                if (!(e instanceof Handler h)) {
                    var info = e instanceof Info i ? adapt(type, i.info()) : new BasicInfo<>(type, (Basic) e);
                    return helper.createUnregisteredRecipeTransferHandler(info).transferRecipe(menu, recipe, slots, player, maxTransfer, doTransfer);
                }
                Recipe own = legacy.apply(recipe, slots);
                if (own == null) return helper.createInternalError();
                return modern(helper, Jei1122Transfer.run(h.handler(), menu, own, player, maxTransfer, doTransfer), own, slots);
            } catch (RuntimeException | LinkageError ex) {
                LOG.debug("1.12.2 JEI transfer of {} failed: {}", uid, ex.toString());
                return helper.createInternalError();
            }
        }
    }

    /** A slot-range registration as the modern JEI's recipe transfer info. */
    private record BasicInfo<R>(RecipeType<R> type, Basic basic) implements mezz.jei.api.recipe.transfer.IRecipeTransferInfo<LegacyMenu1122, R> {
        @Override
        public Class<? extends LegacyMenu1122> getContainerClass() {
            return LegacyMenu1122.class;
        }

        @Override
        public Optional<MenuType<LegacyMenu1122>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public RecipeType<R> getRecipeType() {
            return type;
        }

        @Override
        public boolean canHandle(LegacyMenu1122 menu, R recipe) {
            return Jei1122Transfer.accepts(basic, menu.legacy());
        }

        @Override
        public List<Slot> getRecipeSlots(LegacyMenu1122 menu, R recipe) {
            return Jei1122Transfer.range(menu, basic.recipeStart(), basic.recipeCount());
        }

        @Override
        public List<Slot> getInventorySlots(LegacyMenu1122 menu, R recipe) {
            return Jei1122Transfer.range(menu, basic.inventoryStart(), basic.inventoryCount());
        }
    }

    /** A legacy IRecipeTransferInfo (slot lists the mod computes from its container) as the modern one. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <R> mezz.jei.api.recipe.transfer.IRecipeTransferInfo<LegacyMenu1122, R> adapt(RecipeType<R> type, IRecipeTransferInfo info) {
        return new mezz.jei.api.recipe.transfer.IRecipeTransferInfo<>() {
            @Override
            public Class<? extends LegacyMenu1122> getContainerClass() {
                return LegacyMenu1122.class;
            }

            @Override
            public Optional<MenuType<LegacyMenu1122>> getMenuType() {
                return Optional.empty();
            }

            @Override
            public RecipeType<R> getRecipeType() {
                return type;
            }

            @Override
            public boolean canHandle(LegacyMenu1122 menu, R recipe) {
                return info.canHandle(menu.legacy());
            }

            @Override
            public List<Slot> getRecipeSlots(LegacyMenu1122 menu, R recipe) {
                return Jei1122Transfer.slots(menu, info.getRecipeSlots(menu.legacy()));
            }

            @Override
            public List<Slot> getInventorySlots(LegacyMenu1122 menu, R recipe) {
                return Jei1122Transfer.slots(menu, info.getInventorySlots(menu.legacy()));
            }

            @Override
            public boolean requireCompleteSets(LegacyMenu1122 menu, R recipe) {
                return info.requireCompleteSets();
            }
        };
    }
}
