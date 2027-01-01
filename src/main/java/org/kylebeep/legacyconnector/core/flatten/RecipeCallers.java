package org.kylebeep.legacyconnector.core.flatten;

import java.util.Locale;
import java.util.Set;

/**
 * Whether legacy code is asking "does this stack match that recipe input" rather than "may these two stacks merge". A deepslate ore reads
 * as the ore's own item to legacy code, and stack comparison with tags tells the two apart so that they never merge ({@code mcc$sameVariant}),
 * but a machine recipe written for the ore must accept both: mods match their recipe inputs with the same comparison
 * ({@code ItemStack.areItemStackTagsEqual}, IC2's {@code StackUtil.isStackEqual} behind {@code RecipeInput.matches}). Only asked when the
 * two stacks differ in exactly that way, so the stack walk is rare.
 *
 * <p>What decides is who asks: the nearest caller that is a recipe or a storage, by its class, the classes above it and its interfaces. A method's name
 * says nothing of it. Storages have a {@code matches} too, for "does this stack go to what I hold": taken for a recipe, they put two different things together
 * and gave one of them back twice.
 */
public final class RecipeCallers {
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private enum Kind { RECIPE, STORAGE, OTHER }

    /**
     * Simple names of the types (of every supported version, and Forge's) whose implementations hold stacks. They are asked before the recipes: today's player
     * inventory, crafting table and furnace are kinds of a RecipeBookMenu, and a click in them only moves stacks.
     */
    private static final Set<String> STORAGES = Set.of("IInventory", "ISidedInventory", "IItemHandler", "IItemHandlerModifiable", "Container", "AbstractContainerMenu", "Slot");

    private static final ClassValue<Kind> KINDS = new ClassValue<>() {
        @Override
        protected Kind computeValue(Class<?> type) {
            if (isGameType(type, STORAGES)) return Kind.STORAGE;
            return isRecipe(type) ? Kind.RECIPE : Kind.OTHER;
        }
    };

    private RecipeCallers() {}

    /** True when the nearest caller that is a recipe or a storage is a recipe, a recipe's input or a recipe lookup. */
    public static boolean matching() {
        return WALKER.walk(frames -> frames.skip(1).limit(14).map(f -> {
            String method = f.getMethodName();
            if (method.startsWith("getRecipe") || method.startsWith("findRecipe") || method.startsWith("getMatchingRecipe")) return Kind.RECIPE;
            return KINDS.get(f.getDeclaringClass());
        }).filter(k -> k != Kind.OTHER).findFirst().orElse(Kind.OTHER) == Kind.RECIPE);
    }

    /** Whether the class, one above it or an interface is a recipe's or an ingredient's. The layer's own helpers with such a name only carry recipes about. */
    private static boolean isRecipe(Class<?> type) {
        if (type == null) return false;
        String name = type.getName().substring(type.getName().lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if ((name.contains("recipe") || name.contains("ingredient")) && (!type.getName().startsWith("org.kylebeep."))) return true;
        for (Class<?> i : type.getInterfaces()) if (isRecipe(i)) return true;
        return isRecipe(type.getSuperclass());
    }

    private static boolean isGameType(Class<?> type, Set<String> names) {
        if (type == null) return false;
        if (names.contains(type.getSimpleName()) && (type.getName().contains("net.minecraft") || type.getName().startsWith("net.neoforged."))) return true;
        for (Class<?> i : type.getInterfaces()) if (isGameType(i, names)) return true;
        return isGameType(type.getSuperclass(), names);
    }
}
