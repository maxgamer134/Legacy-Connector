package org.kylebeep.legacyconnector.core.registry;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.NameMappings;

/**
 * Which legacy item the numbered kinds (subtypes) of a base id belong to. Two items whose names make one base id ({@code Gear} and {@code gear}) would
 * otherwise share the names of their kinds too, which are kept by base id and number: the second one's kind 1 was called what the first one's is. The item
 * that asks for a kind first has it. Another item's kind of that number is named after that item's own base id ({@link #own}): {@code gear_lc2_iron}, or
 * {@code gear_lc2_1} without a name, never a plain {@code iron}, which could be the id of content registered later. One instance per legacy version.
 */
public final class KindBases {
    /** base id|number -> the legacy item. */
    private final Map<String, Object> holders = new HashMap<>();
    private final Map<Object, ResourceLocation> own = new IdentityHashMap<>();

    /** The base id for a kind of the item that is being registered: {@code base}, or the item's own when another item has that kind. */
    public synchronized ResourceLocation of(Object item, ResourceLocation base, int number) {
        Object holder = holders.putIfAbsent(base + "|" + number, item);
        return holder == null || holder == item ? base : own(item, base);
    }

    /** The base id a registered kind was named after. */
    public synchronized ResourceLocation known(Object item, ResourceLocation base, int number) {
        Object holder = holders.get(base + "|" + number);
        return holder == null || holder == item ? base : own.getOrDefault(item, base);
    }

    /** The item's own id in place of {@code base}, which another one has: its first variant's, and its kinds' base ({@link LegacyRegistrar#ownId}). */
    public synchronized ResourceLocation own(Object item, ResourceLocation base) {
        ResourceLocation id = own.get(item);
        if (id == null) {
            id = LegacyRegistrar.ownId(base);
            NameMappings.reserve(id);
            own.put(item, id);
        }
        return id;
    }

    /** The replacement takes the item's place. */
    public synchronized void replaced(Object item, Object replacement) {
        ResourceLocation id = own.get(item);
        if (id != null) own.put(replacement, id);
        holders.replaceAll((kind, holder) -> holder == item ? replacement : holder);
    }

    /** The name of a kind with the item's own base id {@code from} in front; just the name when that is {@code base}. */
    public static Supplier<String> named(ResourceLocation from, ResourceLocation base, Supplier<String> name) {
        if (from.equals(base)) return name;
        return () -> {
            String raw = name.get();
            String path = raw == null ? null : NameMappings.ownPath(raw.replaceFirst("^(item|tile)\\.", ""));
            return path == null || path.equals(base.getPath()) ? null : from.getPath() + "_" + path;
        };
    }
}
