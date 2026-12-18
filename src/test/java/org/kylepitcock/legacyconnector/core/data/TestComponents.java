package org.kylepitcock.legacyconnector.core.data;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The mod's data components for unit tests. The mod registers them at load, which a unit test never reaches, so a test
 * binds one stand-in per component here. The binding is shared by every test of the JVM and never undone: a stack made in
 * one test keeps the same component type in the next, and a test passes alone, in a subset and in any order.
 */
public final class TestComponents {
    private static final DataComponentType<Integer> LEGACY_META_STAND_IN =
            DataComponentType.<Integer>builder().persistent(Codec.INT).build();

    private TestComponents() {}

    /** Binds {@link CompatComponents#LEGACY_META} unless something bound it already. */
    public static synchronized void bindLegacyMeta() {
        if (CompatComponents.LEGACY_META.isBound()) return;
        try {
            var field = DeferredHolder.class.getDeclaredField("holder");
            field.setAccessible(true);
            field.set(CompatComponents.LEGACY_META, Holder.direct(LEGACY_META_STAND_IN));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot bind the legacy-meta component for tests", e);
        }
    }
}
