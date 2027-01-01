package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;

/**
 * Forge 36's {@code Item.Properties.setISTER(Supplier<Callable<ItemStackTileEntityRenderer>>)}: the item renderer of an item, given with its properties.
 * Forge 37 asked the item for it ({@code initializeClient}); NeoForge 1.21.1 takes it in {@code RegisterClientExtensionsEvent}, where {@link Client1165}
 * hands every recorded one over. Common code: the renderer types stay erased here.
 */
public final class Isters1165 {
    private Isters1165() {}

    private static final Map<Item.Properties, Supplier<Callable<?>>> PROPERTIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Item, Supplier<Callable<?>>> ITEMS = Collections.synchronizedMap(new LinkedHashMap<>());

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Item.Properties setISTER(Item.Properties p, Supplier ister) {
        if (ister != null) PROPERTIES.put(p, (Supplier<Callable<?>>) ister);
        return p;
    }

    /** A read of Forge's private {@code Item.Properties.ister}. */
    @SuppressWarnings("rawtypes")
    public static Supplier propertiesIster(Item.Properties p) {
        return PROPERTIES.get(p);
    }

    /** A write of it: null takes the renderer away. */
    @SuppressWarnings("rawtypes")
    public static void setPropertiesIster(Item.Properties p, Supplier ister) {
        if (ister == null) PROPERTIES.remove(p);
        else setISTER(p, ister);
    }

    /** Called when an item is built ({@code Item} constructor, through {@link Harvest1165#itemMade}). */
    static void itemMade(Item item, Item.Properties p) {
        if (PROPERTIES.isEmpty()) return;
        Supplier<Callable<?>> ister = PROPERTIES.get(p);
        if (ister != null) ITEMS.put(item, ister);
    }

    /** The items built with a renderer, and the renderer's supplier. */
    static Map<Item, Supplier<Callable<?>>> items() {
        synchronized (ITEMS) {
            return Map.copyOf(ITEMS);
        }
    }

    static Supplier<Callable<?>> of(Item item) {
        return ITEMS.get(item);
    }

    /**
     * A read of Forge 36's {@code Item.ister} ({@code ReflectedFields1165}): a supplier of the item's renderer, made once, as Forge 36's item kept it; null
     * when the item has none, and on a dedicated server (Forge 36 built the renderer on the client only).
     */
    static Supplier<Object> fieldValue(Item item) {
        if (of(item) == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        return () -> Client1165.ownRenderer(item);
    }

    /**
     * A write of Forge 36's {@code Item.ister}: a library that registers item renderers sets the field at client setup, after the items were built
     * ({@code Item.Properties.setISTER} had no item to give then). The item renders with it from here on; null takes the renderer away.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void fieldSet(Item item, Object value) {
        if (value == null) {
            ITEMS.remove(item);
        } else if (value instanceof Supplier supplier) {
            ITEMS.put(item, () -> (Callable<Object>) supplier::get);
        } else {
            throw new IllegalArgumentException("Legacy Connector: Item.ister takes a Supplier, not " + value.getClass().getName());
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Client1165.rendererChanged(item);
    }
}
