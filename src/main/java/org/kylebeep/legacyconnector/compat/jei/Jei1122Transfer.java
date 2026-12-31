package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferRegistry;
import legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.transfer.BasicRecipeTransferInfo;
import legacyconnector.v1_12_2.mezz.jei.transfer.PlayerRecipeTransferHandler;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBrewingStand;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;

/**
 * Recipe transfer for 1.12.2 JEI plugins: the plus button of a bridged category moves the recipe's ingredients into the open legacy
 * container. Here is what the plugins registered and how it applies to a container, for {@link Jei1122Fill} (JEI) and EMI.
 */
public final class Jei1122Transfer {
    private Jei1122Transfer() {}

    /** What a legacy plugin registered. */
    public sealed interface Entry permits Basic, Handler, Info {
        String uid();
    }

    public record Basic(Class<?> containerClass, String uid, int recipeStart, int recipeCount, int inventoryStart, int inventoryCount) implements Entry {}

    public record Handler(IRecipeTransferHandler<?> handler, String uid) implements Entry {}

    /** The category of a handler that takes every recipe. */
    static final String UNIVERSAL = legacyconnector.v1_12_2.mezz.jei.config.Constants.UNIVERSAL_RECIPE_TRANSFER_UID;

    public record Info(IRecipeTransferInfo<?> info) implements Entry {
        @Override
        public String uid() {
            return info.getRecipeCategoryUid();
        }
    }

    static IRecipeTransferRegistry registry(List<Entry> into) {
        return new IRecipeTransferRegistry() {
            @Override
            public void addRecipeTransferHandler(Class<? extends legacyconnector.v1_12_2.net.minecraft.inventory.Container> containerClass, String uid,
                    int recipeSlotStart, int recipeSlotCount, int inventorySlotStart, int inventorySlotCount) {
                if (containerClass != null && uid != null) into.add(new Basic(containerClass, uid, recipeSlotStart, recipeSlotCount, inventorySlotStart, inventorySlotCount));
            }

            @Override
            public void addRecipeTransferHandler(IRecipeTransferHandler<?> handler, String uid) {
                if (handler != null && uid != null) into.add(new Handler(handler, uid));
            }

            @SuppressWarnings("deprecation")
            @Override
            public void addRecipeTransferHandler(IRecipeTransferHandler<?> handler) {
                if (handler != null && handler.getRecipeCategoryUid() != null) into.add(new Handler(handler, handler.getRecipeCategoryUid()));
            }

            @Override
            public void addRecipeTransferHandler(IRecipeTransferInfo<?> info) {
                if (info != null && info.getRecipeCategoryUid() != null) into.add(new Info(info));
            }

            @Override
            public void addUniversalRecipeTransferHandler(IRecipeTransferHandler<?> handler) {
                if (handler != null) into.add(new Handler(handler, UNIVERSAL));
            }
        };
    }

    // ------------------------------------------------------------------ errors

    /** JEI 4's transfer errors, kept as data until the viewer shows them. */
    public record Error(IRecipeTransferError.Type type, String message, Collection<Integer> slots) implements IRecipeTransferError {
        @Override
        public Type getType() {
            return type;
        }
    }

    static final IRecipeTransferHandlerHelper HELPER = new IRecipeTransferHandlerHelper() {
        @Override
        public IRecipeTransferError createInternalError() {
            return new Error(IRecipeTransferError.Type.INTERNAL, null, List.of());
        }

        @Override
        public IRecipeTransferError createUserErrorWithTooltip(String message) {
            return new Error(IRecipeTransferError.Type.USER_FACING, message, List.of());
        }

        @Override
        public IRecipeTransferError createUserErrorForSlots(String message, Collection<Integer> slots) {
            return new Error(IRecipeTransferError.Type.USER_FACING, message, slots == null ? List.of() : List.copyOf(slots));
        }
    };

    /** The text of a legacy error, "" when it has none. */
    public static String message(IRecipeTransferError legacy) {
        return legacy instanceof Error e && e.message() != null ? e.message()
                : legacy instanceof legacyconnector.v1_12_2.mezz.jei.transfer.RecipeTransferErrorTooltip t ? String.join("\n", t.mcc$message()) : "";
    }

    // ------------------------------------------------------------------ what a registration says of a container

    /** The legacy handler a container and category have, for a plugin that asks the recipe registry. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static IRecipeTransferHandler<?> handlerFor(legacyconnector.v1_12_2.net.minecraft.inventory.Container container, String uid) {
        var bridge = Jei1122Host.current;
        Entry e = bridge == null ? null : find(bridge.transfers(), container, uid);
        if (e == null || e instanceof Handler) return e == null ? null : ((Handler) e).handler();
        IRecipeTransferInfo info = e instanceof Info i ? i.info() : infoOf((Basic) e);
        return new BasicRecipeTransferHandler<>(legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper(), HELPER, info);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IRecipeTransferInfo<?> infoOf(Basic b) {
        return new BasicRecipeTransferInfo((Class) b.containerClass(), b.uid(), b.recipeStart(), b.recipeCount(), b.inventoryStart(), b.inventoryCount());
    }

    /** What JEI 4 itself registered for the game's containers. */
    private static Entry vanilla(Class<?> container, String uid) {
        boolean crafting = VanillaRecipeCategoryUid.CRAFTING.equals(uid);
        if (container == ContainerWorkbench.class && crafting) return new Basic(container, uid, 1, 9, 10, 36);
        if (container == ContainerPlayer.class && crafting) return new Handler(new PlayerRecipeTransferHandler(HELPER), uid);
        if (container == ContainerFurnace.class && VanillaRecipeCategoryUid.SMELTING.equals(uid)) return new Basic(container, uid, 0, 1, 3, 36);
        if (container == ContainerFurnace.class && VanillaRecipeCategoryUid.FUEL.equals(uid)) return new Basic(container, uid, 1, 1, 3, 36);
        if (container == ContainerBrewingStand.class && VanillaRecipeCategoryUid.BREWING.equals(uid)) return new Basic(container, uid, 0, 4, 5, 36);
        return container == ContainerRepair.class && VanillaRecipeCategoryUid.ANVIL.equals(uid) ? new Basic(container, uid, 0, 2, 3, 36) : null;
    }

    /**
     * The registration for the container and the category as JEI 4 looked it up: that very class, not a parent of it; the last one when there are
     * several; one for the category before one for all. JEI's basic handler is given as its slots, which the viewer fills itself.
     */
    public static Entry find(List<Entry> entries, legacyconnector.v1_12_2.net.minecraft.inventory.Container container, String uid) {
        if (container == null || uid == null) return null;
        Class<?> cls = classOf(container);
        Entry found = last(entries, cls, uid);
        if (found == null) found = vanilla(cls, uid);
        if (found == null) found = last(entries, cls, UNIVERSAL);
        // a subclass has its own way
        return found instanceof Handler h && h.handler().getClass() == BasicRecipeTransferHandler.class ? new Info(((BasicRecipeTransferHandler<?>) h.handler()).info()) : found;
    }

    private static Entry last(List<Entry> entries, Class<?> container, String uid) {
        Entry found = null;
        for (Entry e : entries) {
            try {
                if (e.uid().equals(uid) && containerOf(e) == container) found = e;
            } catch (RuntimeException | LinkageError ex) {
                if (Jei1122Host.FAILED.add(e.getClass())) Jei1122Host.LOG.debug("1.12.2 JEI transfer registration of {} failed: {}", uid, ex.toString());
            }
        }
        return found;
    }

    private static Class<?> containerOf(Entry e) {
        return e instanceof Basic b ? b.containerClass() : e instanceof Info i ? i.info().getContainerClass() : ((Handler) e).handler().getContainerClass();
    }

    /** The container's class; for the views of the game's own containers the class 1.12.2 had for them. */
    private static Class<?> classOf(Object container) {
        Class<?> cls = container.getClass();
        while (cls.getPackageName().equals("org.kylebeep.legacyconnector.v1_12_2.gui")) cls = cls.getSuperclass();
        return cls;
    }

    /** Whether the registration is for that container. */
    public static boolean accepts(Entry e, legacyconnector.v1_12_2.net.minecraft.inventory.Container container) {
        return container != null && containerOf(e) == classOf(container);
    }

    /** Slots of a container by their first number and count. */
    public static List<Slot> range(LegacyMenu1122 menu, int start, int count) {
        List<Slot> out = new ArrayList<>();
        for (int i = Math.max(0, start); i < start + count && i < menu.slots.size(); i++) out.add(menu.getSlot(i));
        return out;
    }

    /** The modern slots of legacy ones. */
    public static List<Slot> slots(LegacyMenu1122 menu, List<legacyconnector.v1_12_2.net.minecraft.inventory.Slot> legacy) {
        List<Slot> out = new ArrayList<>();
        if (legacy != null) for (var s : legacy) if (s != null && s.slotNumber >= 0 && s.slotNumber < menu.slots.size()) out.add(menu.getSlot(s.slotNumber));
        return out;
    }

    /** Runs a plugin's own handler on the recipe laid out again; its error, or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IRecipeTransferError run(IRecipeTransferHandler handler, LegacyMenu1122 menu, Recipe recipe, Player player, boolean maxTransfer, boolean doTransfer) {
        var layout = recipe.category().layoutOf(recipe);
        var legacyPlayer = EntityBridge1122.wrap(player);
        if (!(legacyPlayer instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer ep)) return HELPER.createInternalError();
        return handler.transferRecipe(menu.legacy(), layout, ep, maxTransfer, doTransfer);
    }
}
