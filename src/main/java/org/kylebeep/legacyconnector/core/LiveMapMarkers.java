package org.kylebeep.legacyconnector.core;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The markers of one of the game's maps as the map of names an old mod reads and writes: what the game marks is seen, what the mod marks is on the map
 * and sent to those who hold it. {@code M} is the marker class of the mod's version. A marker a mod put is given back as the same object (it may be of
 * a class of its own) until the game has another one under that name.
 */
public abstract class LiveMapMarkers<M> extends AbstractMap<String, M> {
    private final MapItemSavedData map;
    private final Map<String, M> own = new HashMap<>();

    protected LiveMapMarkers(MapItemSavedData map) {
        this.map = map;
    }

    /** The marker of the mod's version for one of the game's. */
    protected abstract M old(MapDecoration marker);

    protected abstract MapDecoration today(M marker, Optional<Component> name);

    private M of(String id, MapDecoration marker) {
        M mine = own.get(id);
        if (mine != null) {
            if (today(mine, marker.name()).equals(marker)) return mine;
            own.remove(id);
        }
        return old(marker);
    }

    private void count(MapDecoration marker, int step) {
        if (marker != null && marker.type().value().trackCount()) map.trackedDecorationCount += step;
    }

    @Override
    public int size() {
        return map.decorations.size();
    }

    @Override
    public boolean containsKey(Object id) {
        return map.decorations.containsKey(id);
    }

    @Override
    public M get(Object id) {
        MapDecoration marker = map.decorations.get(id);
        return marker == null ? null : of((String) id, marker);
    }

    @Override
    public M put(String id, M marker) {
        MapDecoration before = map.decorations.get(id);
        M answer = before == null ? null : of(id, before);
        MapDecoration now = today(marker, before == null ? Optional.empty() : before.name());
        own.put(id, marker);
        if (!now.equals(before)) {
            map.decorations.put(id, now);
            count(before, -1);
            count(now, 1);
            map.setDecorationsDirty();
        }
        return answer;
    }

    @Override
    public M remove(Object id) {
        MapDecoration before = map.decorations.get(id);
        if (before == null) return null;
        M answer = of((String) id, before);
        own.remove(id);
        map.removeDecoration((String) id);
        return answer;
    }

    @Override
    public Set<Entry<String, M>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public int size() {
                return map.decorations.size();
            }

            @Override
            public Iterator<Entry<String, M>> iterator() {
                Iterator<Entry<String, MapDecoration>> all = map.decorations.entrySet().iterator();
                return new Iterator<>() {
                    private Entry<String, MapDecoration> last;

                    @Override
                    public boolean hasNext() {
                        return all.hasNext();
                    }

                    @Override
                    public Entry<String, M> next() {
                        last = all.next();
                        String id = last.getKey();
                        return new SimpleEntry<>(id, of(id, last.getValue())) {
                            @Override
                            public M setValue(M marker) {
                                LiveMapMarkers.this.put(id, marker); // a name that is there: the iterator stays good
                                return super.setValue(marker);
                            }
                        };
                    }

                    @Override
                    public void remove() {
                        if (last == null) throw new IllegalStateException();
                        String id = last.getKey();
                        MapDecoration gone = last.getValue();
                        all.remove();
                        last = null;
                        own.remove(id);
                        count(gone, -1);
                        map.setDecorationsDirty();
                    }
                };
            }
        };
    }
}
