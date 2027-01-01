package org.kylebeep.legacyconnector.core;

import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;

/**
 * An old version's objects for the game's explosions, one for each: every event, block and entity an explosion reaches gets the same one, and for an
 * explosion a mod made itself that is the mod's own object. The object holds the game's, so it is held softly here.
 */
public final class ExplosionViews<T> {
    private final Map<Explosion, SoftReference<T>> views = new WeakHashMap<>();

    public synchronized T get(Explosion modern) {
        var ref = views.get(modern);
        return ref == null ? null : ref.get();
    }

    public synchronized void put(Explosion modern, T old) {
        views.put(modern, new SoftReference<>(old));
    }

    /** The entities an explosion hits after a mod's handler had the list {@code old}: without those it took out, with those it put in. */
    public static <E> void entities(List<Entity> hit, List<E> before, List<E> after, Function<E, Entity> modern) {
        if (after.equals(before)) return;
        var now = new ArrayList<Entity>();
        var seen = new IdentityHashMap<Entity, Boolean>();
        for (int i = 0; i < before.size(); i++) if (before.get(i) == null) seen.put(hit.get(i), true); // one the handler could not see stays
        now.addAll(seen.keySet());
        for (E old : after) {
            Entity entity = old == null ? null : modern.apply(old);
            if (entity != null && seen.put(entity, true) == null) now.add(entity);
        }
        hit.clear();
        hit.addAll(now);
    }
}
