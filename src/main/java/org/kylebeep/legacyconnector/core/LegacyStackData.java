package org.kylebeep.legacyconnector.core;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/**
 * What the 1.12.2 capability providers of a stack hold (a bag's contents), as a component of the stack. A provider changes without telling the stack, so
 * the component is brought up to date where the data leaves the stack: before a copy, a save and a comparison. Asked for every stack of the game: without
 * 1.12.2 mods nothing is done, and the shim is not loaded.
 */
public final class LegacyStackData {
    private LegacyStackData() {}

    /** The 1.12.2 side, which knows the providers. */
    public interface Keeper {
        void keep(ItemStack stack);

        void beforeComparing(ItemStack a, ItemStack b);
    }

    private static volatile Keeper keeper;

    public static void keeper(Keeper k) {
        keeper = k;
    }

    /** The stack's component says what its providers hold now. */
    public static void keep(ItemStack stack) {
        Keeper k = keeper;
        if (k != null && stack != null) k.keep(stack);
    }

    /** Both components say what the providers hold now, and are there on both stacks or on none. */
    public static void beforeComparing(ItemStack a, ItemStack b) {
        Keeper k = keeper;
        if (k != null) k.beforeComparing(a, b);
    }

    /** The component type, or null while the registry is not bound (unit tests, early loading). */
    public static DataComponentType<CompoundTag> capsType() {
        var holder = CompatComponents.FORGE_CAPS_1122;
        return holder.isBound() ? holder.get() : null;
    }

    /** The changes without the capability data, which 1.12.2 did not send, nor compare in recipes and trades. */
    public static DataComponentPatch withoutCaps(DataComponentPatch patch) {
        if (patch.isEmpty()) return patch;
        var type = capsType();
        return type == null || patch.getPatch(type) == null ? patch : patch.forget(t -> t == type);
    }

    /** The stack itself, or a copy without the capability data. */
    public static ItemStack withoutCaps(ItemStack stack) {
        var type = capsType();
        if (type == null || stack.isEmpty()) return stack;
        ItemStack out = stack.copy();
        out.remove(type);
        return out;
    }

    /** Whether two stacks are the same but for what capability providers hold. */
    public static boolean sameButCaps(ItemStack a, ItemStack b) {
        if (a == b) return true;
        if (a.getCount() != b.getCount() || !a.is(b.getItem())) return false;
        return a.isEmpty() || a.getComponents().equals(b.getComponents()) || withoutCaps(a.getComponentsPatch()).equals(withoutCaps(b.getComponentsPatch()));
    }
}
