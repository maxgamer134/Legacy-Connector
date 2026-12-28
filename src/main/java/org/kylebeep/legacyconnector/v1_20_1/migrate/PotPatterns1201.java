package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.DecoratedPotPattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorated pot patterns: in 1.20.1 the registry held plain {@code String}s (the texture came from the registry key: {@code entity/decorated_pot/<key path>}),
 * in 1.21.1 it holds {@link DecoratedPotPattern} records ({@code entity/decorated_pot/<asset id path>}). A 1.20.1 mod that registers its sherd pattern
 * through a registration library the layer does not translate (a native NeoForge build of the library hands the mod's supplier straight to the registry)
 * leaves a {@code String} in the registry, and the client's sheet setup ({@code Sheets}, built while the game window opens) fails on the cast, so the game
 * never starts. After each registry event the strings are replaced by the record 1.20.1 would have drawn: the asset id is the registry key.
 */
public final class PotPatterns1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/PotPatterns");
    private static boolean failed;

    private PotPatterns1201() {}

    /** Replaces every {@code String} value of the decorated pot pattern registry; cheap when there is none. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void fix() {
        if (failed) return;
        var registry = BuiltInRegistries.DECORATED_POT_PATTERN;
        if (!(registry instanceof MappedRegistry mapped)) return;
        var stale = ((java.util.stream.Stream<Holder.Reference<DecoratedPotPattern>>) (Object) registry.listElements())
                .filter(h -> h.isBound() && (Object) h.value() instanceof String).toList();
        if (stale.isEmpty()) return;
        try {
            Field value = Holder.Reference.class.getDeclaredField("value");
            Field byValue = MappedRegistry.class.getDeclaredField("byValue");
            Field toId = MappedRegistry.class.getDeclaredField("toId");
            value.setAccessible(true);
            byValue.setAccessible(true);
            toId.setAccessible(true);
            Map values = (Map) byValue.get(mapped);
            var ids = (it.unimi.dsi.fastutil.objects.Reference2IntMap) toId.get(mapped);
            for (Holder.Reference<DecoratedPotPattern> h : stale) {
                Object old = value.get(h);
                DecoratedPotPattern now = new DecoratedPotPattern(h.key().identifier());
                int id = ids.removeInt(old);
                values.remove(old);
                value.set(h, now);
                values.put(now, h);
                ids.put(now, id);
            }
            LOG.info("{} decorated pot pattern(s) registered in the 1.20.1 form (a plain string) now use the registry key as their texture: {}",
                    stale.size(), stale.stream().map(h -> h.key().identifier().toString()).toList());
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            LOG.warn("Could not convert the 1.20.1 decorated pot patterns {}: {}", stale.stream().map(h -> h.key().identifier().toString()).toList(), e.toString());
        }
    }
}
