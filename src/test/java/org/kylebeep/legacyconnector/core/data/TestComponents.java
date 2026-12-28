package org.kylebeep.legacyconnector.core.data;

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

    private static final DataComponentType<net.minecraft.nbt.CompoundTag> FORGE_CAPS_1122_STAND_IN =
            DataComponentType.<net.minecraft.nbt.CompoundTag>builder().persistent(net.minecraft.nbt.CompoundTag.CODEC).build();

    private TestComponents() {}

    private static final DataComponentType<net.minecraft.nbt.CompoundTag> FORGE_CAPS_STAND_IN =
            DataComponentType.<net.minecraft.nbt.CompoundTag>builder().persistent(net.minecraft.nbt.CompoundTag.CODEC).build();

    /** Binds {@link CompatComponents#LEGACY_META} unless something bound it already. */
    public static synchronized void bindLegacyMeta() {
        bind(CompatComponents.LEGACY_META, LEGACY_META_STAND_IN);
    }

    /** Binds {@link CompatComponents#FORGE_CAPS} unless something bound it already. */
    public static synchronized void bindForgeCaps() {
        bind(CompatComponents.FORGE_CAPS, FORGE_CAPS_STAND_IN);
    }

    /** Binds {@link CompatComponents#FORGE_CAPS_1122} unless something bound it already. */
    public static synchronized void bindForgeCaps1122() {
        bind(CompatComponents.FORGE_CAPS_1122, FORGE_CAPS_1122_STAND_IN);
    }

    /** Registers {@link CompatComponents#TRADE_RULE} unless it is: trades are saved with it. */
    public static synchronized void bindTradeRule() {
        var types = (net.minecraft.core.MappedRegistry<DataComponentType<?>>) net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;
        if (types.getKey(CompatComponents.TRADE_RULE) != null) return;
        types.unfreeze();
        net.minecraft.core.Registry.register(types, net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector", "trade_rule"), CompatComponents.TRADE_RULE);
        types.freeze();
    }

    private static void bind(DeferredHolder<DataComponentType<?>, ?> holder, DataComponentType<?> type) {
        if (holder.isBound()) return;
        try {
            var field = DeferredHolder.class.getDeclaredField("holder");
            field.setAccessible(true);
            field.set(holder, Holder.direct(type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot bind " + holder.getId() + " for tests", e);
        }
    }
}
