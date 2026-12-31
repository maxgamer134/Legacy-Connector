package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * 1.20.1 and older asked an arrow for its item ({@code getPickupItem()}) when it was picked up; 1.21.1 asks in the constructor and again while it loads
 * ({@code getDefaultPickupItem()}, which a translated arrow answers with its {@code getPickupItem()}). A mod's arrow whose item is a field that its own
 * constructor or loading sets afterwards has none at those moments.
 */
public final class ArrowPickup1201 {
    private ArrowPickup1201() {}

    /** The item for 1.21.1's field: a translated arrow that cannot answer yet has an empty one; its own method still answers at pickup. */
    public static ItemStack early(Class<?> arrow, Supplier<ItemStack> item) {
        return LegacyCallers.fromTranslatedJar(arrow) ? orEmpty(item) : item.get();
    }

    static ItemStack orEmpty(Supplier<ItemStack> item) {
        try {
            ItemStack stack = item.get();
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (NullPointerException notSetYet) {
            return ItemStack.EMPTY;
        }
    }
}
