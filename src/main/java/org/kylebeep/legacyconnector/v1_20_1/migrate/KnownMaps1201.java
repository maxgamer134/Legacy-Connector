package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableMap;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

/**
 * An immutable map a mod builds from one of the game's and entries of its own ({@code WeatheringCopper.NEXT_BY_BLOCK}, {@code HoneycombItem.WAXABLES}). Guava
 * refuses a key it gets twice, and 1.21.1 knows things of its own that mods brought to the older game under the game's names: Platform, for Vanilla
 * Backport's copper doors, ended every world with "Multiple entries with same key: weathered_copper_door". Where a repeated thing is the game's, the later
 * entry, the mod's, counts. Any other repetition is refused as it was.
 *
 * <p>This class itself names no game class outside {@link Game}: a mixin config plugin may build a map too, before the game's classes may load.
 */
public final class KnownMaps1201 {
    private KnownMaps1201() {}

    public static <K, V> ImmutableMap<K, V> build(ImmutableMap.Builder<K, V> builder) {
        if (builder instanceof ImmutableBiMap.Builder<K, V> both) return build(both);
        try {
            return builder.build();
        } catch (IllegalArgumentException refused) {
            Map.Entry<K, V>[] entries = entries(builder);
            if (entries == null) throw refused;
            Map<K, V> seen = new HashMap<>();
            for (Map.Entry<K, V> e : entries) if (seen.put(e.getKey(), e.getValue()) != null && !Game.owns(e.getKey())) throw refused;
            return builder.buildKeepingLast();
        }
    }

    public static <K, V> ImmutableBiMap<K, V> build(ImmutableBiMap.Builder<K, V> builder) {
        try {
            return builder.build();
        } catch (IllegalArgumentException refused) {
            Map.Entry<K, V>[] entries = entries(builder);
            if (entries == null) throw refused;
            Map<K, V> values = new LinkedHashMap<>();
            Map<V, K> keys = new HashMap<>();
            for (Map.Entry<K, V> e : entries) {
                K key = e.getKey();
                V value = e.getValue();
                V before = values.remove(key);
                if (before != null) {
                    if (!Game.owns(key)) throw refused;
                    keys.remove(before);
                }
                K other = keys.remove(value);
                if (other != null) {
                    if (!Game.owns(value)) throw refused;
                    values.remove(other);
                }
                values.put(key, value);
                keys.put(value, key);
            }
            return ImmutableBiMap.copyOf(values);
        }
    }

    /** What was put into the builder, in order; null when Guava does not let us see. */
    @SuppressWarnings("unchecked")
    private static <K, V> Map.Entry<K, V>[] entries(ImmutableMap.Builder<K, V> builder) {
        try {
            Field entries = ImmutableMap.Builder.class.getDeclaredField("entries"), size = ImmutableMap.Builder.class.getDeclaredField("size");
            entries.setAccessible(true);
            size.setAccessible(true);
            return java.util.Arrays.copyOf((Map.Entry<K, V>[]) entries.get(builder), size.getInt(builder));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Whether something is registered under the game's own name. */
    private static final class Game {
        static boolean owns(Object thing) {
            if (thing instanceof ResourceKey<?> key) return key.location().getNamespace().equals("minecraft");
            if (thing instanceof Holder<?> holder) return holder.unwrapKey().filter(Game::owns).isPresent();
            for (Registry<?> registry : BuiltInRegistries.REGISTRY) if (named(registry, thing)) return true;
            return false;
        }

        @SuppressWarnings("unchecked")
        private static <T> boolean named(Registry<T> registry, Object thing) {
            return registry.getResourceKey((T) thing).filter(Game::owns).isPresent();
        }
    }
}
