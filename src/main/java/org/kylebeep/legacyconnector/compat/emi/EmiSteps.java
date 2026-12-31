package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroups;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Which recipe of a grouped page ({@link RecipeGroups}) EMI shows. EMI has no link between slots: a slot with several stacks shows the one of the
 * current second, so slots with equally long lists are in step by the clock, and what else belongs to the shown recipe follows the same clock.
 */
public final class EmiSteps {
    private EmiSteps() {}

    /** The recipe of the current second in a list of {@code size}, as EMI's own lists count. */
    static int now(int size) {
        return at(System.currentTimeMillis(), size);
    }

    static int at(long millis, int size) {
        return (int) (millis / 1000L % size);
    }

    /**
     * The recipe EMI's JEI support shows of a grouped JEI page: it makes the slot an EMI ingredient of its own, which may take some of the stacks
     * together as a tag, and shows its part of the current second. The same ingredient is made here once per page and asked.
     */
    public static int shownByJemi(RecipeGroups.Variants v) {
        try {
            List<EmiStack> parts;
            if (v.viewerData instanceof List<?> known) {
                @SuppressWarnings("unchecked") List<EmiStack> l = (List<EmiStack>) known;
                parts = l;
            } else {
                List<EmiStack> in = new ArrayList<>();
                for (int i = 0; i < v.members().size(); i++) in.add(EmiStack.of(v.in(i)));
                EmiIngredient slot = EmiIngredient.of(in);
                parts = new ArrayList<>();
                // a list shows its parts in turn, a tag its first item (ListEmiIngredient is not part of EMI's API jar)
                if (slot.getClass().getName().equals("dev.emi.emi.api.stack.ListEmiIngredient")) {
                    for (Object part : (List<?>) Declared.publicMethod(slot.getClass(), "getIngredients").invoke(slot)) parts.add(((EmiIngredient) part).getEmiStacks().get(0));
                } else {
                    parts.add(slot.getEmiStacks().get(0));
                }
                v.viewerData = parts;
            }
            return v.indexOf(parts.get(now(parts.size())).getItemStack());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return -1;
        }
    }

    // ---------------------------------------------------------------- the stack a recipe screen was opened for

    private static Object asked;
    private static final WeakHashMap<Screen, Object> ASKED_BY_SCREEN = new WeakHashMap<>();
    private static final Object NOTHING = new Object();

    /** EMI opens the recipes of {@code stack} (mixin.compat.EmiLookupMixin); an empty one: a whole category. */
    public static void opening(Object stack) {
        asked = stack;
    }

    private static boolean askedForUses;
    private static final WeakHashMap<Screen, Boolean> USES_BY_SCREEN = new WeakHashMap<>();

    /** EMI is about to open the recipes that use a stack, or those that make it (mixin.compat.EmiLookupMixin). */
    public static void lookingUp(boolean uses) {
        askedForUses = uses;
    }

    /** What the open recipe screen was asked for: one stack, or null for a whole category or several stacks. */
    static EmiStack askedStack() {
        Screen screen = Minecraft.getInstance() == null ? null : Minecraft.getInstance().screen;
        if (screen == null || !screen.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen")) return null;
        Object stack = ASKED_BY_SCREEN.get(screen);
        if (stack == null) {
            stack = asked == null ? NOTHING : asked;
            asked = null;
            ASKED_BY_SCREEN.put(screen, stack);
            USES_BY_SCREEN.put(screen, askedForUses);
        }
        return stack instanceof EmiIngredient i && i.getEmiStacks().size() == 1 ? i.getEmiStacks().get(0) : null;
    }

    /** Whether {@link #askedStack} was asked for what uses it, and not for what makes it. */
    static boolean askedForUses() {
        Screen screen = Minecraft.getInstance() == null ? null : Minecraft.getInstance().screen;
        return screen != null && USES_BY_SCREEN.getOrDefault(screen, false);
    }

    /** The recipe of the page that takes or makes what the open recipe screen was asked for, -1 when it was asked for something else. */
    static int askedFor(RecipeGroups.Variants v) {
        EmiStack stack = askedStack();
        return stack == null ? -1 : v.indexOf(stack.getItemStack());
    }

    // ---------------------------------------------------------------- items a pack took out of EMI

    private static java.lang.reflect.Method isDisabled;
    private static boolean lookedUp;

    /** EMI leaves out every recipe with an output a pack disabled: such an item must not take a whole page with it. */
    static boolean disabled(ItemStack stack) {
        try {
            if (!lookedUp) {
                lookedUp = true;
                isDisabled = Class.forName("dev.emi.emi.runtime.EmiHidden").getMethod("isDisabled", EmiIngredient.class);
            }
            return isDisabled != null && (Boolean) isDisabled.invoke(null, EmiStack.of(stack));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }
}
