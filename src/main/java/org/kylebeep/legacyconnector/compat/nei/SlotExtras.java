package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.lib.vec.Rectangle4i;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.Badge;
import legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What GTNH's NEI showed at a slot besides its item: a text over it ({@link Badge}: the chance of a by-product, an item that stays), lines in its tooltip,
 * and a tank's size. The handler is asked for its stacks each time, as NEI did: a page may change them (a list that scrolls).
 */
public final class SlotExtras {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();

    private SlotExtras() {}

    /** Which of a handler's lists a slot is from. */
    static final int INGREDIENT = 0, RESULT = 1, OTHER = 2;

    private record Found(PositionedStack stack, boolean ingredient) {}

    /** The number of a slot in {@link NeiBridge.Slot#from}: the list and the place in it. */
    static int from(int kind, int index) {
        return kind < 0 ? -1 : index * 3 + kind;
    }

    /** The handler's stacks of a recipe as they are now. */
    private record Stacks(List<PositionedStack> ingredients, PositionedStack result, List<PositionedStack> others) {
        static Stacks of(NeiBridge.Recipe recipe) {
            TemplateRecipeHandler handler = recipe.handler();
            int index = recipe.index();
            return handler == null || index < 0 ? null : new Stacks(handler.getIngredientStacks(index), handler.getResultStack(index), handler.getOtherStacks(index));
        }

        Found of(NeiBridge.Slot slot) {
            if (slot.from() >= 0) {
                int kind = slot.from() % 3, index = slot.from() / 3;
                List<PositionedStack> list = kind == INGREDIENT ? ingredients : others;
                PositionedStack stack = kind == RESULT ? result : list != null && index < list.size() ? list.get(index) : null;
                if (stack != null) return new Found(stack, kind == INGREDIENT);
            }
            PositionedStack stack = at(ingredients, slot.x(), slot.y());
            if (stack != null) return new Found(stack, true);
            if (result != null && result.relx == slot.x() && result.rely == slot.y()) return new Found(result, false);
            stack = at(others, slot.x(), slot.y());
            return stack == null ? null : new Found(stack, false);
        }
    }

    /**
     * Where the handler has the slots of a recipe now, in the order of {@code slots}: a list that scrolls moves its stacks, those it does not show lie far
     * outside the page. A slot of the layer's own stays where it is.
     */
    public static List<java.awt.Point> places(NeiBridge.Recipe recipe, List<NeiBridge.Slot> slots) {
        Stacks stacks = null;
        try {
            stacks = Stacks.of(recipe);
        } catch (RuntimeException | LinkageError e) {
            failed(recipe, e);
        }
        List<java.awt.Point> out = new ArrayList<>(slots.size());
        for (NeiBridge.Slot slot : slots) {
            Found found = stacks == null || slot.from() < 0 ? null : stacks.of(slot);
            out.add(found == null ? new java.awt.Point(slot.x(), slot.y()) : new java.awt.Point(found.stack.relx, found.stack.rely));
        }
        return out;
    }

    /** The handler's stack of the slot, null when it has none there (a slot the layer adds). */
    private static Found at(NeiBridge.Recipe recipe, NeiBridge.Slot slot) {
        try {
            Stacks stacks = Stacks.of(recipe);
            return stacks == null ? null : stacks.of(slot);
        } catch (RuntimeException | LinkageError e) {
            failed(recipe, e);
            return null;
        }
    }

    private static PositionedStack at(List<PositionedStack> stacks, int x, int y) {
        if (stacks != null) for (PositionedStack stack : stacks) if (stack != null && stack.relx == x && stack.rely == y) return stack;
        return null;
    }

    /** The slot as a tank with a size of its own, null for any other. */
    public static PositionedStack.Tank tank(NeiBridge.Recipe recipe, NeiBridge.Slot slot) {
        Found found = slot.fluids().isEmpty() ? null : at(recipe, slot);
        return found != null && found.stack instanceof PositionedStack.Tank tank && tank.width > 0 && tank.height > 0 ? tank : null;
    }

    /** NEI's own where the handler names none. */
    static List<Badge> badges(PositionedStack stack, boolean ingredient) {
        List<Badge> own = stack.getBadges();
        if (own != null) return own;
        if (ingredient && stack.item != null && amount(stack.item) == 0) return List.of(Badge.notConsumed());
        int chance = stack.getChance();
        if (ingredient && chance == 0) return List.of(Badge.notConsumedParallel());
        if (chance == PositionedStack.CHANCE_FULL) return List.of();
        float part = chance / (float) PositionedStack.CHANCE_FULL;
        return List.of(ingredient ? Badge.consumeChance(part) : Badge.outputChance(part));
    }

    /** A plain item is asked for its size only: a stack's whole data is made for the other question. */
    private static int amount(ItemStack stack) {
        int size = ItemStack.mcc$get$stackSize(stack);
        return size > 0 && !StackInfo.isFluidDisplayItem(stack) ? size : StackInfo.getAmount(stack);
    }

    private static boolean showsBadges(NeiBridge.Recipe recipe) {
        return legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipeTab.getHandlerInfo(recipe.handler()).getShowBadge();
    }

    /** Draws the texts of a slot whose item is at {@code x}, {@code y}. */
    public static void draw(NeiBridge.Recipe recipe, NeiBridge.Slot slot, GuiGraphics graphics, int x, int y) {
        Found found = at(recipe, slot);
        if (found == null || !showsBadges(recipe)) return;
        List<Badge> badges = badges(found.stack, found.ingredient);
        if (badges.isEmpty()) return;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        RenderContext.beginGui(graphics);
        try {
            for (Badge badge : badges) badge.draw(new Rectangle4i(x, y, found.stack.width, found.stack.height));
        } catch (RuntimeException | LinkageError e) {
            failed(recipe, e);
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }

    /** The lines NEI added to the tooltip of a slot's item: those of its texts, then the stack's own. */
    public static List<String> tooltip(NeiBridge.Recipe recipe, NeiBridge.Slot slot) {
        Found found = at(recipe, slot);
        if (found == null) return List.of();
        List<String> out = new ArrayList<>();
        try {
            if (showsBadges(recipe)) for (Badge badge : badges(found.stack, found.ingredient)) if (badge.getTooltip() != null) out.addAll(badge.getTooltip());
            List<String> own = found.stack instanceof PositionedStack.Tank tank ? tank.mcc$ownTooltip() : found.stack.getTooltip(); // the viewers name the amount
            if (own != null) out.addAll(own);
        } catch (RuntimeException | LinkageError e) {
            failed(recipe, e);
        }
        return out;
    }

    /** What the slots of a recipe say besides their items: recipes that differ in it are not shown as one. */
    static String signature(NeiBridge.Recipe recipe) {
        TemplateRecipeHandler handler = recipe.handler();
        if (handler == null || recipe.index() < 0) return "";
        StringBuilder out = new StringBuilder();
        try {
            List<PositionedStack> in = handler.getIngredientStacks(recipe.index()), others = handler.getOtherStacks(recipe.index());
            if (in != null) for (PositionedStack stack : in) tell(out, stack, true);
            tell(out, handler.getResultStack(recipe.index()), false);
            if (others != null) for (PositionedStack stack : others) tell(out, stack, false);
        } catch (RuntimeException | LinkageError e) {
            failed(recipe, e);
        }
        return out.toString();
    }

    private static void tell(StringBuilder out, PositionedStack stack, boolean ingredient) {
        if (stack == null) return;
        for (Badge badge : badges(stack, ingredient)) out.append(stack.relx).append(',').append(stack.rely).append(' ').append(badge.getText()).append(';');
    }

    private static void failed(NeiBridge.Recipe recipe, Throwable e) {
        Class<?> type = recipe.handler().getClass();
        if (FAILED.add(type)) LOG.warn("NEI handler {} failed to say what a slot shows besides its item: {}", type.getName(), e.toString());
    }
}
