package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.network.chat.Component;
import net.minecraft.world.Nameable;

/** The name the loot function {@code copy_name} gave an item up to 1.20.1 (read from 1.16.5's and 1.20.1's {@code CopyNameFunction}). */
public final class CopiedNames1201 {
    private CopiedNames1201() {}

    /** {@code getDisplayName()} when the thing says it has a name of its own, else none. */
    public static Component name(Nameable named) {
        return named.hasCustomName() ? named.getDisplayName() : null;
    }
}
