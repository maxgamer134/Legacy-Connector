package org.kylebeep.legacyconnector.v1_18_2.client;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryDelegate1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 40's {@code ItemBlockRenderTypes.canRenderInLayer(state, layer)}: the chunk renderer asked it per terrain layer, and mods' mixins into it changed
 * the layers a block draws in (Blue Skies' see-through leaves, Fusion's connected models). 1.19 replaced it with a layer set per state
 * ({@code getRenderLayers}, the fallback of every model without a {@code render_type}). {@code ItemBlockRenderTypesLegacy1182Mixin} puts the method back
 * (the {@code E} row keeps those mixins) and builds the set from its answers, but only once a mod's handler of it was merged: without one the set is
 * vanilla's and nothing is asked per block.
 */
public final class RenderLayers1182 {
    private RenderLayers1182() {}

    private static volatile Boolean hooked;
    private static MethodHandle canRender;
    /** The vanilla set while the put-back method is asked about it (also guards against asking again from inside). */
    private static final ThreadLocal<ChunkRenderTypeSet> BASE = new ThreadLocal<>();

    private static boolean hooked() {
        Boolean h = hooked;
        if (h == null) hooked = h = detect();
        return h;
    }

    /** A merged injector handler of {@code canRenderInLayer(BlockState, RenderType)}: its parameters start with the target's, then the callback. */
    private static boolean detect() {
        boolean handler = false;
        for (Method m : ItemBlockRenderTypes.class.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length >= 3 && p[0] == BlockState.class && p[1] == RenderType.class && CallbackInfo.class.isAssignableFrom(p[2])) handler = true;
        }
        if (!handler) return false;
        try {
            Method m = ItemBlockRenderTypes.class.getDeclaredMethod("canRenderInLayer", BlockState.class, RenderType.class);
            m.setAccessible(true);
            canRender = MethodHandles.lookup().unreflect(m);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** The put-back method's own answer (before mods' handlers): whether vanilla's set for the state holds the layer. */
    public static boolean baseContains(BlockState state, RenderType layer) {
        ChunkRenderTypeSet base = BASE.get();
        return (base != null ? base : ItemBlockRenderTypes.getRenderLayers(state)).contains(layer);
    }

    /**
     * Forge 40's {@code ItemBlockRenderTypes.getBlockLayerPredicatesView()}: a read-only map from a block's delegate to the test of its layers, which answers
     * the solid layer for a block without an entry (its default return value). Forge copied its map when it was asked after a change, so a map a mod holds
     * does not follow later changes; this one is a copy too, made at every call. Leaves have no special case here, as in Forge ({@code canRenderInLayer}
     * tests them before the map).
     */
    public static Map<RegistryDelegate1182<?>, Predicate<RenderType>> getBlockLayerPredicatesView() {
        synchronized (ItemBlockRenderTypes.class) {
            Object2ObjectOpenHashMap<RegistryDelegate1182<?>, Predicate<RenderType>> map = predicates(ItemBlockRenderTypes.BLOCK_RENDER_TYPES.size());
            ItemBlockRenderTypes.BLOCK_RENDER_TYPES.forEach((block, layers) -> map.put(RegistryNames1182.delegate(block), layers::contains));
            return Collections.unmodifiableMap(map);
        }
    }

    /** Forge 40's {@code ItemBlockRenderTypes.getFluidLayerPredicatesView()}, like {@link #getBlockLayerPredicatesView()}: a fluid has one layer in 1.21.1. */
    public static Map<RegistryDelegate1182<?>, Predicate<RenderType>> getFluidLayerPredicatesView() {
        synchronized (ItemBlockRenderTypes.class) {
            Object2ObjectOpenHashMap<RegistryDelegate1182<?>, Predicate<RenderType>> map = predicates(ItemBlockRenderTypes.TYPE_BY_FLUID.size());
            ItemBlockRenderTypes.TYPE_BY_FLUID.forEach((fluid, layer) -> map.put(RegistryNames1182.delegate(fluid), layer::equals));
            return Collections.unmodifiableMap(map);
        }
    }

    private static Object2ObjectOpenHashMap<RegistryDelegate1182<?>, Predicate<RenderType>> predicates(int size) {
        Object2ObjectOpenHashMap<RegistryDelegate1182<?>, Predicate<RenderType>> map = new Object2ObjectOpenHashMap<>(size, 0.5F);
        map.defaultReturnValue(type -> type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid());
        return map;
    }

    /** The layers {@code canRenderInLayer} accepts, when mods' handlers change vanilla's set; null to keep it. */
    public static ChunkRenderTypeSet layers(BlockState state, ChunkRenderTypeSet base) {
        if (base == null || BASE.get() != null || !hooked()) return null;
        BASE.set(base);
        try {
            List<RenderType> out = new ArrayList<>(5);
            boolean changed = false;
            for (RenderType layer : legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.chunkBufferLayers()) {
                boolean now = (boolean) canRender.invokeExact(state, layer);
                if (now) out.add(layer);
                changed |= now != base.contains(layer);
            }
            return changed ? ChunkRenderTypeSet.of(out) : null;
        } catch (Throwable t) {
            return null;
        } finally {
            BASE.remove();
        }
    }
}
