package org.kylebeep.legacyconnector.v1_16_5.client;

import com.google.common.collect.ImmutableMap;
import it.unimi.dsi.fastutil.objects.AbstractObject2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.DimensionSpecialEffectsManager;

/**
 * 1.16-1.18's {@code DimensionSpecialEffects.EFFECTS} (Forge 36-40; mods made public by access transformer or read through a mixin accessor): the
 * effects of each effects id, which {@code forType(dimensionType)} answered. Mods put their own effects there for their dimensions' ids (and set their
 * sky, cloud and weather handlers on them, {@link Sky1165}). In 1.21.1 {@code forType} asks NeoForge's {@code DimensionSpecialEffectsManager}, built
 * once from {@code RegisterDimensionSpecialEffectsEvent}; vanilla's own {@code EFFECTS} map is no longer read, so a mod's entry there was never used
 * and its dimension drew with the overworld's effects (with any handler set on those, for every dimension that shares them).
 * <p>
 * Reads of the field answer this view: an id a mod put answers the mod's effects, any other id the effects the game uses. What mods put is answered by
 * the manager too ({@code DimensionEffects1165Mixin}), so {@code forType} gives the mod's effects for its id, as in 1.16; putting a vanilla id
 * replaces the effects of every dimension that uses that id, as it did then.
 */
public final class DimensionEffects1165 {
    private static final Map<Identifier, DimensionSpecialEffects> PUT = new ConcurrentHashMap<>();
    private static final Object2ObjectMap<Identifier, DimensionSpecialEffects> VIEW = new View();
    private static final VarHandle MANAGER_EFFECTS = managerEffects();
    /** Set once a mod put an entry: the manager's lookup asks this class only then. */
    private static volatile boolean any;

    private DimensionEffects1165() {}

    /** {@code DimensionSpecialEffects.EFFECTS} (a read of the field, or a static accessor of it). */
    public static Object2ObjectMap<Identifier, DimensionSpecialEffects> effects() {
        return VIEW;
    }

    /** The effects a mod put for this id, null for none (the manager's own then). */
    public static DimensionSpecialEffects put(Identifier id) {
        return any && id != null ? PUT.get(id) : null;
    }

    /** The effects the game registered (vanilla's and NeoForge mods'), keyed by id; empty before the manager was built. */
    @SuppressWarnings("unchecked")
    static Map<Identifier, DimensionSpecialEffects> game() {
        Object map = MANAGER_EFFECTS == null ? null : MANAGER_EFFECTS.get();
        return map instanceof Map<?, ?> m ? (Map<Identifier, DimensionSpecialEffects>) m : ImmutableMap.of();
    }

    private static VarHandle managerEffects() {
        try {
            return MethodHandles.privateLookupIn(DimensionSpecialEffectsManager.class, MethodHandles.lookup())
                    .findStaticVarHandle(DimensionSpecialEffectsManager.class, "EFFECTS", ImmutableMap.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final class View extends AbstractObject2ObjectMap<Identifier, DimensionSpecialEffects> {
        @Override
        public DimensionSpecialEffects get(Object key) {
            DimensionSpecialEffects own = PUT.get(key);
            return own != null ? own : game().get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return PUT.containsKey(key) || game().containsKey(key);
        }

        @Override
        public DimensionSpecialEffects put(Identifier key, DimensionSpecialEffects value) {
            DimensionSpecialEffects before = get(key);
            if (value == null) PUT.remove(key);
            else {
                PUT.put(key, value);
                any = true;
            }
            return before;
        }

        @Override
        public DimensionSpecialEffects remove(Object key) {
            // only what a mod put can be taken back; the game's registrations stay
            return PUT.remove(key);
        }

        @Override
        public int size() {
            return merged().size();
        }

        @Override
        public ObjectSet<Object2ObjectMap.Entry<Identifier, DimensionSpecialEffects>> object2ObjectEntrySet() {
            ObjectArraySet<Object2ObjectMap.Entry<Identifier, DimensionSpecialEffects>> out = new ObjectArraySet<>();
            for (Map.Entry<Identifier, DimensionSpecialEffects> e : merged().entrySet()) out.add(new BasicEntry<>(e.getKey(), e.getValue()));
            return out;
        }

        private static Map<Identifier, DimensionSpecialEffects> merged() {
            Map<Identifier, DimensionSpecialEffects> out = new LinkedHashMap<>(game());
            out.putAll(PUT);
            return out;
        }
    }
}
